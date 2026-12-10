package org.crochet.payment.service;

import org.crochet.common.exception.BadRequestException;
import org.crochet.common.exception.ResourceNotFoundException;
import org.crochet.content.setting.Setting;
import org.crochet.content.setting.SettingUtil;
import org.crochet.payment.entity.PaymentTransaction;
import org.crochet.payment.entity.Subscription;
import org.crochet.payment.enums.PaymentStatus;
import org.crochet.payment.enums.PlanType;
import org.crochet.payment.enums.SubscriptionStatus;
import org.crochet.payment.repository.PaymentTransactionRepository;
import org.crochet.payment.repository.SubscriptionRepository;
import org.crochet.user.entity.User;
import org.crochet.user.enums.RoleType;
import org.crochet.user.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @Mock
    private PaymentTransactionRepository paymentTransactionRepository;
    @Mock
    private SubscriptionRepository subscriptionRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private SettingUtil settingUtil;
    @Mock
    private PaymentProvider paypalProvider;

    private PaymentService paymentService;

    @BeforeEach
    void setUp() {
        when(paypalProvider.getProviderName()).thenReturn("PAYPAL");
        paymentService = new PaymentService(
                paymentTransactionRepository,
                subscriptionRepository,
                userRepository,
                settingUtil,
                List.of(paypalProvider));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void getPrices_withConfiguredSettings_returnsConfiguredPrices() {
        when(settingUtil.getSettingsMap()).thenReturn(Map.of(
                "PAYMENT_MONTHLY_PRICE", Setting.builder().key("PAYMENT_MONTHLY_PRICE").value("14.50").build(),
                "PAYMENT_YEARLY_PRICE", Setting.builder().key("PAYMENT_YEARLY_PRICE").value("140.00").build()
        ));

        Map<String, BigDecimal> prices = paymentService.getPrices();

        assertThat(prices)
                .containsEntry("MONTHLY", new BigDecimal("14.50"))
                .containsEntry("YEARLY", new BigDecimal("140.00"));
    }

    @Test
    void getPrices_withMissingOrInvalidSettings_fallsBackToDefaults() {
        when(settingUtil.getSettingsMap()).thenReturn(Map.of(
                "PAYMENT_MONTHLY_PRICE", Setting.builder().key("PAYMENT_MONTHLY_PRICE").value("invalid").build()
        ));

        Map<String, BigDecimal> prices = paymentService.getPrices();

        assertThat(prices)
                .containsEntry("MONTHLY", new BigDecimal("9.99"))
                .containsEntry("YEARLY", new BigDecimal("99.99"));
    }

    @Test
    void createPayment_validMethod_createsProviderOrderAndSavesPendingTransaction() {
        var user = User.builder().id("user-1").email("alice@example.com").role(RoleType.USER).build();
        authenticateUser(user);
        when(subscriptionRepository.findByUserIdAndStatus("user-1", SubscriptionStatus.ACTIVE))
                .thenReturn(Optional.empty());
        when(settingUtil.getSettingsMap()).thenReturn(Map.of());
        var expectedResponse = new PaymentProvider.PaymentOrderResponse("order-123", "https://paypal.test/approve");
        when(paypalProvider.createOrder(new BigDecimal("9.99"), "USD", "https://app/return", "https://app/cancel"))
                .thenReturn(expectedResponse);

        var response = paymentService.createPayment("paypal", PlanType.MONTHLY, "https://app/return", "https://app/cancel");

        assertThat(response).isEqualTo(expectedResponse);
        var transactionCaptor = ArgumentCaptor.forClass(PaymentTransaction.class);
        verify(paymentTransactionRepository).save(transactionCaptor.capture());
        var saved = transactionCaptor.getValue();
        assertThat(saved.getUser()).isSameAs(user);
        assertThat(saved.getPaymentMethod()).isEqualTo("PAYPAL");
        assertThat(saved.getProviderOrderId()).isEqualTo("order-123");
        assertThat(saved.getAmount()).isEqualByComparingTo("9.99");
        assertThat(saved.getCurrency()).isEqualTo("USD");
        assertThat(saved.getStatus()).isEqualTo(PaymentStatus.PENDING);
    }

    @Test
    void createPayment_unknownMethod_throwsBadRequestWithoutSavingTransaction() {
        var user = User.builder().id("user-1").email("alice@example.com").build();
        authenticateUser(user);
        when(subscriptionRepository.findByUserIdAndStatus("user-1", SubscriptionStatus.ACTIVE))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> paymentService.createPayment("STRIPE", PlanType.MONTHLY, "https://app/r", "https://app/c"))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Payment method not supported");

        verify(paymentTransactionRepository, never()).save(any());
    }

    @Test
    void createPayment_unauthenticatedUser_throwsBadRequest() {
        assertThatThrownBy(() -> paymentService.createPayment("PAYPAL", PlanType.MONTHLY, "https://app/r", "https://app/c"))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("User not authenticated");

        verify(paymentTransactionRepository, never()).save(any());
    }

    @Test
    void createPayment_userWithActiveSubscription_throwsBadRequest() {
        var user = User.builder().id("user-1").email("alice@example.com").build();
        authenticateUser(user);
        var activeSub = Subscription.builder()
                .user(user)
                .status(SubscriptionStatus.ACTIVE)
                .endDate(LocalDateTime.now().plusDays(15))
                .build();
        when(subscriptionRepository.findByUserIdAndStatus("user-1", SubscriptionStatus.ACTIVE))
                .thenReturn(Optional.of(activeSub));

        assertThatThrownBy(() -> paymentService.createPayment("PAYPAL", PlanType.MONTHLY, "https://app/r", "https://app/c"))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("You already have an active premium subscription.");

        verify(paypalProvider, never()).createOrder(any(), any(), any(), any());
        verify(paymentTransactionRepository, never()).save(any());
    }

    @Test
    void capturePayment_success_completesTransactionActivatesSubscriptionAndUpgradesUser() {
        var user = User.builder().id("user-1").email("alice@example.com").role(RoleType.USER).build();
        var transaction = PaymentTransaction.builder()
                .user(user)
                .paymentMethod("PAYPAL")
                .providerOrderId("order-123")
                .amount(new BigDecimal("9.99"))
                .currency("USD")
                .status(PaymentStatus.PENDING)
                .build();
        when(paymentTransactionRepository.findByProviderOrderId("order-123")).thenReturn(Optional.of(transaction));
        when(paypalProvider.captureOrder("order-123"))
                .thenReturn(new PaymentProvider.PaymentCaptureResponse(true, "cap-456", "COMPLETED", new BigDecimal("9.99")));
        when(settingUtil.getSettingsMap()).thenReturn(Map.of());
        when(subscriptionRepository.save(any(Subscription.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        boolean result = paymentService.capturePayment("order-123");

        assertThat(result).isTrue();
        assertThat(transaction.getStatus()).isEqualTo(PaymentStatus.COMPLETED);
        assertThat(transaction.getProviderCaptureId()).isEqualTo("cap-456");

        var subCaptor = ArgumentCaptor.forClass(Subscription.class);
        verify(subscriptionRepository).save(subCaptor.capture());
        var subscription = subCaptor.getValue();
        assertThat(subscription.getUser()).isSameAs(user);
        assertThat(subscription.getPlanType()).isEqualTo(PlanType.MONTHLY);
        assertThat(subscription.getStatus()).isEqualTo(SubscriptionStatus.ACTIVE);
        assertThat(subscription.getEndDate()).isEqualTo(subscription.getStartDate().plusMonths(1));
        assertThat(transaction.getSubscription()).isSameAs(subscription);

        assertThat(user.getRole()).isEqualTo(RoleType.PREMIUM_USER);
        verify(userRepository).save(user);
        verify(paymentTransactionRepository, times(2)).save(transaction);
    }

    @Test
    void capturePayment_yearlySuccess_activatesYearlySubscription() {
        var user = User.builder().id("user-2").email("bob@example.com").role(RoleType.USER).build();
        var transaction = PaymentTransaction.builder()
                .user(user)
                .paymentMethod("PAYPAL")
                .providerOrderId("order-yearly")
                .amount(new BigDecimal("99.99"))
                .currency("USD")
                .status(PaymentStatus.PENDING)
                .build();
        when(paymentTransactionRepository.findByProviderOrderId("order-yearly")).thenReturn(Optional.of(transaction));
        when(paypalProvider.captureOrder("order-yearly"))
                .thenReturn(new PaymentProvider.PaymentCaptureResponse(true, "cap-yearly", "COMPLETED", new BigDecimal("99.99")));
        when(settingUtil.getSettingsMap()).thenReturn(Map.of());
        when(subscriptionRepository.save(any(Subscription.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        boolean result = paymentService.capturePayment("order-yearly");

        assertThat(result).isTrue();
        var subCaptor = ArgumentCaptor.forClass(Subscription.class);
        verify(subscriptionRepository).save(subCaptor.capture());
        var subscription = subCaptor.getValue();
        assertThat(subscription.getPlanType()).isEqualTo(PlanType.YEARLY);
        assertThat(subscription.getEndDate()).isEqualTo(subscription.getStartDate().plusYears(1));
    }

    @Test
    void capturePayment_providerFailure_marksTransactionFailedAndReturnsFalse() {
        var user = User.builder().id("user-1").role(RoleType.USER).build();
        var transaction = PaymentTransaction.builder()
                .user(user)
                .paymentMethod("PAYPAL")
                .providerOrderId("order-fail")
                .amount(new BigDecimal("9.99"))
                .currency("USD")
                .status(PaymentStatus.PENDING)
                .build();
        when(paymentTransactionRepository.findByProviderOrderId("order-fail")).thenReturn(Optional.of(transaction));
        when(paypalProvider.captureOrder("order-fail"))
                .thenReturn(new PaymentProvider.PaymentCaptureResponse(false, null, "FAILED", BigDecimal.ZERO));

        boolean result = paymentService.capturePayment("order-fail");

        assertThat(result).isFalse();
        assertThat(transaction.getStatus()).isEqualTo(PaymentStatus.FAILED);
        verify(paymentTransactionRepository).save(transaction);
        verify(subscriptionRepository, never()).save(any());
        verify(userRepository, never()).save(any());
    }

    @Test
    void capturePayment_amountMismatch_marksTransactionFailedAndThrowsBadRequest() {
        var user = User.builder().id("user-1").role(RoleType.USER).build();
        var transaction = PaymentTransaction.builder()
                .user(user)
                .paymentMethod("PAYPAL")
                .providerOrderId("order-mismatch")
                .amount(new BigDecimal("9.99"))
                .currency("USD")
                .status(PaymentStatus.PENDING)
                .build();
        when(paymentTransactionRepository.findByProviderOrderId("order-mismatch")).thenReturn(Optional.of(transaction));
        when(paypalProvider.captureOrder("order-mismatch"))
                .thenReturn(new PaymentProvider.PaymentCaptureResponse(true, "cap-1", "COMPLETED", new BigDecimal("1.00")));

        assertThatThrownBy(() -> paymentService.capturePayment("order-mismatch"))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Payment amount mismatch");

        assertThat(transaction.getStatus()).isEqualTo(PaymentStatus.FAILED);
        verify(paymentTransactionRepository).save(transaction);
        verify(subscriptionRepository, never()).save(any());
        verify(userRepository, never()).save(any());
    }

    @Test
    void capturePayment_transactionNotFound_throwsResourceNotFound() {
        when(paymentTransactionRepository.findByProviderOrderId("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> paymentService.capturePayment("missing"))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Payment transaction not found");
    }

    @Test
    void capturePayment_alreadyProcessed_throwsBadRequest() {
        var transaction = PaymentTransaction.builder()
                .paymentMethod("PAYPAL")
                .providerOrderId("order-done")
                .status(PaymentStatus.COMPLETED)
                .build();
        when(paymentTransactionRepository.findByProviderOrderId("order-done")).thenReturn(Optional.of(transaction));

        assertThatThrownBy(() -> paymentService.capturePayment("order-done"))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Payment is already processed");

        verify(paypalProvider, never()).captureOrder(any());
    }

    private void authenticateUser(User user) {
        var authentication = mock(Authentication.class);
        when(authentication.isAuthenticated()).thenReturn(true);
        when(authentication.getPrincipal()).thenReturn(user);
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
    }
}
