package edu.course.cms.store;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import java.time.LocalDateTime;
import org.apache.ibatis.reflection.MetaObject;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class MapperConfiguration {
    @Bean
    MybatisPlusInterceptor pageInterceptor() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        interceptor.addInnerInterceptor(new PaginationInnerInterceptor(DbType.H2));
        return interceptor;
    }

    @Bean
    MetaObjectHandler timestamps() {
        return new MetaObjectHandler() {
            @Override
            public void insertFill(MetaObject object) {
                LocalDateTime now = LocalDateTime.now();
                strictInsertFill(object, "createdAt", LocalDateTime.class, now);
                strictInsertFill(object, "updatedAt", LocalDateTime.class, now);
            }

            @Override
            public void updateFill(MetaObject object) {
                setFieldValByName("updatedAt", LocalDateTime.now(), object);
            }
        };
    }
}
