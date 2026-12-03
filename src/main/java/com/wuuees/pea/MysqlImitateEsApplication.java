package com.wuuees.pea;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableScheduling
@ConfigurationPropertiesScan
@MapperScan("com.wuuees.pea.mapper")
@SpringBootApplication
public class MysqlImitateEsApplication {

    public static void main(String[] args) {
        SpringApplication.run(MysqlImitateEsApplication.class, args);
    }

}
