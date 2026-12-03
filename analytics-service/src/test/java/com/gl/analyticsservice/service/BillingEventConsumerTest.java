package com.gl.analyticsservice.service;

import billing.event.BillingEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class BillingEventConsumerTest {

    @Mock
    private EmailService emailService;

    @InjectMocks
    private BillingEventConsumer consumer;

    private byte[] buildEvent(String status, String accountId){
        return BillingEvent.newBuilder()
                .setPatientId("p-001")
                .setStatus(status)
                .setAccountId(accountId)
                .setPatientEmail("sample@example.com")
                .setPatientName("sample")
                .setBillingAmount("1000")
                .build()
                .toByteArray();
    }

    @Test
    void consumeBillingEvent_whenCreated_shouldSendWelcomeEmail(){
        byte[] payload = buildEvent("CREATED", "acc-123");

        consumer.consumeBillingEvent(payload);
        verify(emailService).sendWelcomeEmail(
                "sample@example.com",
                "sample",
                "p-001",
                "acc-123",
                "1000",
                "",
                ""
        );
    }

    @Test
    void consumeBillingEvent_whenDuplicate_shouldNotSendEmail(){
        byte[] payload = buildEvent("CREATED", "ALREADY_EXISTS");

        consumer.consumeBillingEvent(payload);
        verifyNoInteractions(emailService);
    }

    @Test
    void consumeBillingEvent_whenFailed_shouldNotSendEmail(){
        byte[] payload = buildEvent("FAILED", "");
        consumer.consumeBillingEvent(payload);
        verifyNoInteractions(emailService);
    }
}
