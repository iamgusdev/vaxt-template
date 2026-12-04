package com.valcub.integrations.persistence;

import org.apache.ibatis.annotations.Mapper;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.Configuration;

/**
 * Official MyBatis Spring Boot integration configuration.
 * Scans {@code com.valcub.modules} and {@code com.valcub.integrations.persistence} for {@link Mapper} interfaces.
 */
@Configuration
@MapperScan(
        basePackages = {"com.valcub.modules", "com.valcub.integrations.persistence"},
        annotationClass = Mapper.class
)
public class MyBatisConfig {
}
