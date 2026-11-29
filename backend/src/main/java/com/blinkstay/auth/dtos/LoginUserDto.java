package com.blinkstay.auth.dtos;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LoginUserDto {
    private String username;
    private String password;
    /**
     * "Keep me logged in". Missing (null) means not ticked.
     */
    private Boolean rememberMe;
}
