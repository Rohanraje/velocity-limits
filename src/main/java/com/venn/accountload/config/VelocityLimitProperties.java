package com.venn.accountload.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.math.BigDecimal;

@Configuration
@ConfigurationProperties(prefix = "velocity")
@Getter
@Setter
public class VelocityLimitProperties {

    private BigDecimal dailyAmountLimit;
    private BigDecimal weeklyAmountLimit;
    private int dailyLoadCountLimit;
}
