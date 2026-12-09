package com.ecops;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * ECops 后端启动类。
 */
@SpringBootApplication
@MapperScan("com.ecops.mapper")
public class EcopsApplication {

    public static void main(String[] args) {
        SpringApplication.run(EcopsApplication.class, args);
    }

}
