package com.brd;

import javax.sql.DataSource;
import org.apache.ibatis.session.SqlSessionFactory;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.SqlSessionTemplate;
import com.brd.walmart.WalmartCutoffMapper;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class BrdMyBatisConfiguration {
    @Bean("brdSqlSessionFactory")
    SqlSessionFactory brdSqlSessionFactory(DataSource dataSource) throws Exception {
        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(dataSource);
        SqlSessionFactory result = factory.getObject();
        result.getConfiguration().addMapper(BrdMapper.class);
        result.getConfiguration().addMapper(TaskMapper.class);
        result.getConfiguration().addMapper(CompanyMapper.class);
        result.getConfiguration().addMapper(MiscSetupMapper.class);
        result.getConfiguration().addMapper(WalmartCutoffMapper.class);
        return result;
    }

    @Bean("brdSqlSessionTemplate")
    SqlSessionTemplate brdSqlSessionTemplate(@Qualifier("brdSqlSessionFactory") SqlSessionFactory factory) {
        return new SqlSessionTemplate(factory);
    }

    @Bean
    BrdMapper brdMapper(@Qualifier("brdSqlSessionTemplate") SqlSessionTemplate template) {
        return template.getMapper(BrdMapper.class);
    }

    @Bean
    TaskMapper taskMapper(@Qualifier("brdSqlSessionTemplate") SqlSessionTemplate template) {
        return template.getMapper(TaskMapper.class);
    }

    @Bean
    CompanyMapper companyMapper(@Qualifier("brdSqlSessionTemplate") SqlSessionTemplate template) {
        return template.getMapper(CompanyMapper.class);
    }

    @Bean
    MiscSetupMapper miscSetupMapper(@Qualifier("brdSqlSessionTemplate") SqlSessionTemplate template) {
        return template.getMapper(MiscSetupMapper.class);
    }

    @Bean
    WalmartCutoffMapper walmartCutoffMapper(@Qualifier("brdSqlSessionTemplate") SqlSessionTemplate template) {
        return template.getMapper(WalmartCutoffMapper.class);
    }
}
