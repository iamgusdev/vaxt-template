package com.valcub;

import com.valcub.vaxt.annotation.EnableVaxtRedisson;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Vaxt Template application entry point.
 */
@EnableVaxtRedisson
@SpringBootApplication
public class VaxtTemplateApplication {

    public static void main(String[] args) {
        SpringApplication.run(VaxtTemplateApplication.class, args);
    }
}
