package com.fixforward.matching.config;

import org.aopalliance.intercept.MethodInterceptor;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.config.RetryInterceptorBuilder;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Durable readiness queue with bounded retries and a dead-letter route. */
@Configuration(proxyBeanMethods = false)
public class MatchingRabbitMqConfiguration {

    @Bean
    TopicExchange matchingEventsExchange(
            @Value("${matching.events.exchange}") String exchangeName) {
        return new TopicExchange(exchangeName, true, false);
    }

    @Bean
    DirectExchange matchingDeadLetterExchange(
            @Value("${matching.events.dead-letter-exchange}") String exchangeName) {
        return new DirectExchange(exchangeName, true, false);
    }

    @Bean
    Queue matchingReadinessQueue(
            @Value("${matching.events.queue}") String queueName,
            @Value("${matching.events.dead-letter-exchange}") String deadLetterExchange,
            @Value("${matching.events.dead-letter-routing-key}") String deadLetterRoutingKey) {
        return QueueBuilder.durable(queueName)
                .deadLetterExchange(deadLetterExchange)
                .deadLetterRoutingKey(deadLetterRoutingKey)
                .build();
    }

    @Bean
    Binding matchingReadinessBinding(
            @Qualifier("matchingReadinessQueue") Queue queue,
            @Qualifier("matchingEventsExchange") TopicExchange exchange,
            @Value("${matching.events.routing-key}") String routingKey) {
        return BindingBuilder.bind(queue).to(exchange).with(routingKey);
    }

    @Bean
    Queue matchingReadinessDeadLetterQueue(
            @Value("${matching.events.dead-letter-queue}") String queueName) {
        return QueueBuilder.durable(queueName).build();
    }

    @Bean
    Binding matchingReadinessDeadLetterBinding(
            @Qualifier("matchingReadinessDeadLetterQueue") Queue queue,
            @Qualifier("matchingDeadLetterExchange") DirectExchange exchange,
            @Value("${matching.events.dead-letter-routing-key}") String routingKey) {
        return BindingBuilder.bind(queue).to(exchange).with(routingKey);
    }

    @Bean
    MessageConverter matchingRabbitMessageConverter() {
        return new JacksonJsonMessageConverter();
    }

    @Bean
    MethodInterceptor matchingRabbitRetryAdvice() {
        return RetryInterceptorBuilder.stateless()
                .maxRetries(2)
                .backOffOptions(500, 2.0, 5_000)
                .build();
    }

    @Bean
    SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(
            ConnectionFactory connectionFactory,
            MessageConverter matchingRabbitMessageConverter,
            MethodInterceptor matchingRabbitRetryAdvice) {
        SimpleRabbitListenerContainerFactory factory =
                new SimpleRabbitListenerContainerFactory();
        factory.setConnectionFactory(connectionFactory);
        factory.setMessageConverter(matchingRabbitMessageConverter);
        factory.setDefaultRequeueRejected(false);
        factory.setAdviceChain(matchingRabbitRetryAdvice);
        return factory;
    }
}
