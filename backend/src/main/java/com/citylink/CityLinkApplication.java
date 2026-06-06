package com.citylink;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableScheduling
@MapperScan("com.citylink.mapper")
@SpringBootApplication
public class CityLinkApplication {
    public static void main(String[] args) {
        SpringApplication.run(CityLinkApplication.class, args);
    }
}
