package tn.cinema.cards;

import org.springframework.boot.web.servlet.ServletRegistrationBean;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.ws.config.annotation.EnableWs;
import org.springframework.ws.soap.server.endpoint.SoapFaultDefinition;
import org.springframework.ws.soap.server.endpoint.SoapFaultMappingExceptionResolver;
import org.springframework.ws.transport.http.MessageDispatcherServlet;
import org.springframework.ws.wsdl.wsdl11.DefaultWsdl11Definition;
import org.springframework.xml.xsd.SimpleXsdSchema;
import java.util.Properties;

@Configuration
@EnableWs
public class SoapConfiguration {
    @Bean
    ServletRegistrationBean<MessageDispatcherServlet> soapServlet(ApplicationContext context) {
        var servlet = new MessageDispatcherServlet();
        servlet.setApplicationContext(context);
        servlet.setTransformWsdlLocations(true);
        return new ServletRegistrationBean<>(servlet, "/ws/*");
    }

    @Bean
    SimpleXsdSchema cardsSchema() {
        return new SimpleXsdSchema(new ClassPathResource("cards.xsd"));
    }

    @Bean(name = "cards")
    DefaultWsdl11Definition cardsWsdl(SimpleXsdSchema cardsSchema) {
        var definition = new DefaultWsdl11Definition();
        definition.setPortTypeName("CardsPort");
        definition.setLocationUri("/ws");
        definition.setTargetNamespace(CardEndpoint.NAMESPACE);
        definition.setSchema(cardsSchema);
        return definition;
    }

    @Bean
    SoapFaultMappingExceptionResolver soapFaultResolver() {
        var resolver = new SoapFaultMappingExceptionResolver();
        var mappings = new Properties();
        mappings.setProperty(CardNotFoundException.class.getName(), "CLIENT,Card not found");
        mappings.setProperty(InsufficientBalanceException.class.getName(), "CLIENT,Insufficient balance");
        mappings.setProperty(IllegalArgumentException.class.getName(), "CLIENT,Invalid request");
        resolver.setExceptionMappings(mappings);
        var defaultFault = new SoapFaultDefinition();
        defaultFault.setFaultCode(SoapFaultDefinition.SERVER);
        resolver.setDefaultFault(defaultFault);
        resolver.setOrder(1);
        return resolver;
    }
}
