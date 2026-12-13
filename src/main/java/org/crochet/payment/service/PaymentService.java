package org.crochet.payment.service;

import lombok.extern.slf4j.Slf4j;
import org.crochet.common.exception.BadRequestException;
import org.crochet.common.exception.ResourceNotFoundException;
import org.crochet.payment.enums.PaymentStatus;
import org.crochet.payment.enums.PlanType;
import org.crochet.user.enums.RoleType;
import org.crochet.payment.enums.SubscriptionStatus;
import org.crochet.payment.entity.PaymentTransaction;
import org.crochet.payment.entity.Subscription;
import org.crochet.user.entity.User;
import org.crochet.content.setting.Setting;
import org.crochet.content.setting.SettingUtil;
import org.crochet.payment.repository.PaymentTransactionRepository;
import org.crochet.payment.repository.SubscriptionRepository;
import org.crochet.user.repository.UserRepository;
import org.crochet.security.SecurityUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
public class PaymentService {

    private final PaymentTransactionRepository paymentTransactionRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final UserRepository userRepository;
    private final Map<String, PaymentProvider> paymentProviders;
    private final SettingUtil settingUtil;

    public PaymentService(PaymentTransactionRepository paymentTransactionRepository,
            SubscriptionRepository subscriptionRepository,
            UserRepository userRepository,
            SettingUtil settingUtil,
            List<PaymentProvider> providerList) {
        this.paymentTransactionRepository = paymentTransactionRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.userRepository = userRepository;
        this.settingUtil = settingUtil;
        this.paymentProviders = providerList.stream()
                .collect(Collectors.toMap(PaymentProvider::getProviderName, Function.identity()));
    }

    private BigDecimal getPrice(PlanType planType) {
        String key = planType == PlanType.MONTHLY ? "PAYMENT_MONTHLY_PRICE" : "PAYMENT_YEARLY_PRICE";
        String defaultValue = planType == PlanType.MONTHLY ? "9.99" : "99.99";

        Setting setting = settingUtil.getSettingsMap().get(key);
        String value = setting != null ? setting.getValue() : defaultValue;

        try {
            return new BigDecimal(value);
        } catch (NumberFormatException e) {
            log.error("Invalid price format in settings for key {}: {}", key, value);
            return new BigDecimal(defaultValue);
        }
    }
    
    public Map<String, BigDecimal> getPrices() {
        return Map.of(
            "MONTHLY", getPrice(PlanType.MONTHLY),
            "YEARLY", getPrice(PlanType.YEARLY)
        );
    }

    @Transactional
    public PaymentProvider.PaymentOrderResponse createPayment(String paymentMethod, PlanType planType, String returnUrl,
            String cancelUrl) {
        User currentUser = SecurityUtils.getCurrentUser();
        if (currentUser == null) {
            throw new BadRequestException("User not authenticated");
        }

        // Check if user is already PREMIUM
        Optional<Subscription> activeSub = subscriptionRepository.findByUserIdAndStatus(currentUser.getId(),
                SubscriptionStatus.ACTIVE);
        if (activeSub.isPresent() && activeSub.get().getEndDate().isAfter(LocalDateTime.now())) {
            throw new BadRequestException("You already have an active premium subscription.");
        }

        PaymentProvider provider = paymentProviders.get(paymentMethod.toUpperCase());
        if (provider == null) {
            throw new BadRequestException("Payment method not supported");
        }

        BigDecimal amount = getPrice(planType);

        // Call provider to create order
        PaymentProvider.PaymentOrderResponse orderResponse = provider.createOrder(amount, "USD", returnUrl, cancelUrl);

        // Save pending transaction
        PaymentTransaction transaction = PaymentTransaction.builder()
                .user(currentUser)
                .paymentMethod(paymentMethod.toUpperCase())
                .providerOrderId(orderResponse.orderId())
                .amount(amount)
                .currency("USD")
                .status(PaymentStatus.PENDING)
                .build();
        paymentTransactionRepository.save(transaction);

        return orderResponse;
    }

    @Transactional
    public boolean capturePayment(String orderId) {
        PaymentTransaction transaction = paymentTransactionRepository.findByProviderOrderId(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment transaction not found"));

        if (transaction.getStatus() != PaymentStatus.PENDING) {
            throw new BadRequestException("Payment is already processed");
        }

        PaymentProvider provider = paymentProviders.get(transaction.getPaymentMethod());
        PaymentProvider.PaymentCaptureResponse captureResponse = provider.captureOrder(orderId);

        if (captureResponse.success()) {
            // Verify amount
            if (captureResponse.amount().compareTo(transaction.getAmount()) != 0) {
                log.warn("Captured amount {} does not match requested amount {}", captureResponse.amount(),
                        transaction.getAmount());
                transaction.setStatus(PaymentStatus.FAILED);
                paymentTransactionRepository.save(transaction);
                throw new BadRequestException("Payment amount mismatch");
            }

            // Update transaction
            transaction.setStatus(PaymentStatus.COMPLETED);
            transaction.setProviderCaptureId(captureResponse.captureId());
            paymentTransactionRepository.save(transaction);

            // Create/Update subscription
            User user = transaction.getUser();
            BigDecimal monthlyPrice = getPrice(PlanType.MONTHLY);
            BigDecimal yearlyPrice = getPrice(PlanType.YEARLY);

            BigDecimal diffMonthly = transaction.getAmount().subtract(monthlyPrice).abs();
            BigDecimal diffYearly = transaction.getAmount().subtract(yearlyPrice).abs();

            PlanType planType = diffMonthly.compareTo(diffYearly) < 0 ? PlanType.MONTHLY : PlanType.YEARLY;
            LocalDateTime now = LocalDateTime.now();
            LocalDateTime endDate = planType == PlanType.MONTHLY ? now.plusMonths(1) : now.plusYears(1);

            Subscription subscription = Subscription.builder()
                    .user(user)
                    .planType(planType)
                    .status(SubscriptionStatus.ACTIVE)
                    .startDate(now)
                    .endDate(endDate)
                    .build();
            subscription = subscriptionRepository.save(subscription);

            // Link subscription to transaction
            transaction.setSubscription(subscription);
            paymentTransactionRepository.save(transaction);

            // Update user role to PREMIUM_USER
            user.setRole(RoleType.PREMIUM_USER);
            userRepository.save(user);

            return true;
        } else {
            transaction.setStatus(PaymentStatus.FAILED);
            paymentTransactionRepository.save(transaction);
            return false;
        }
    }
}
