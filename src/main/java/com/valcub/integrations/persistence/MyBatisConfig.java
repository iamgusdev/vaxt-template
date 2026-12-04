package com.valcub.integrations.persistence;

import org.apache.ibatis.annotations.Mapper;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.Configuration;

/**
 * Official MyBatis Spring Boot integration configuration.
 * Only interfaces annotated with {@link Mapper} under {@code com.valcub.modules} are registered.
 */
@Configuration
@MapperScan(basePackages = "com.valcub.modules", annotationClass = Mapper.class)
public class MyBatisConfig {
}
