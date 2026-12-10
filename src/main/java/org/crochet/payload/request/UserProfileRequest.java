package org.crochet.payload.request;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.crochet.constant.AppConstant;

import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class UserProfileRequest {
    @Size(max = 255, message = "Name must not exceed 255 characters")
    private String name;
    private String imageUrl;
    @Size(max = 20, message = "Phone must not exceed 20 characters")
    private String phone;
    @PastOrPresent(message = "Birth date cannot be in the future")
    @JsonFormat(pattern = AppConstant.DATE_NOT_TIME_PATTERN)
    private LocalDate birthDate;
    @Size(max = 10, message = "Gender must not exceed 10 characters")
    private String gender;
    private String backgroundImageUrl;
}
