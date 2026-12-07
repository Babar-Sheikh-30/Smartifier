package com.bytesolutions.smartifier.sms.unit;

import com.bytesolutions.smartifier.account.services.AccountService;
import com.bytesolutions.smartifier.sms.models.SmsPreference;
import com.bytesolutions.smartifier.sms.controllers.SmsPreferenceController;
import com.bytesolutions.smartifier.sms.providers.SmsSender;
import com.bytesolutions.smartifier.sms.services.SmsPreferenceService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

import java.security.Principal;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SmsPreferenceControllerTest {

    private SmsPreferenceService preferences;
    private SmsPreferenceController controller;
    private Principal principal;

    @BeforeEach
    void setUp() {
        preferences = mock(SmsPreferenceService.class);
        controller = new SmsPreferenceController(preferences);
        principal = () -> "member@example.com";
    }

    @Test
    void getsCurrentSmsPreference() {
        when(preferences.isOptedIn("member@example.com"))
                .thenReturn(true);

        var response = controller.getSettings(principal);

        assertTrue(response.optedIn());
        verify(preferences).isOptedIn("member@example.com");
    }

    @Test
    void enablesSmsForAuthenticatedMember() {
        when(preferences.updatePreference("member@example.com", true))
                .thenReturn(new SmsPreference(
                        "member-1", true, Instant.now(), Instant.now()));

        var request = new SmsPreferenceController.UpdateSmsSettings(true);
        var response = controller.updateSettings(principal, request);

        assertTrue(response.optedIn());
        verify(preferences).updatePreference("member@example.com", true);
    }

    @Test
    void disablesSmsForAuthenticatedMember() {
        when(preferences.updatePreference("member@example.com", false))
                .thenReturn(new SmsPreference(
                        "member-1", false, Instant.now(), Instant.now()));

        var request = new SmsPreferenceController.UpdateSmsSettings(false);
        var response = controller.updateSettings(principal, request);

        assertFalse(response.optedIn());
        verify(preferences).updatePreference("member@example.com", false);
    }

    @Test
    void savesOptInForMemberOutsideDemo() {
        SmsSender sender = mock(SmsSender.class);
        enableDemoSending("+14165550101", sender);

        assertTrue(controller.updateSettings(principal,
                new SmsPreferenceController.UpdateSmsSettings(true)).optedIn());

        verify(preferences).updatePreference(principal.getName(), true);
        verifyNoInteractions(sender);
    }

    @Test
    void keepsOptInWhenDemoDeliveryFails() {
        SmsSender sender = mock(SmsSender.class);
        enableDemoSending("+14165550100", sender);
        doThrow(new IllegalStateException("Provider unavailable"))
                .when(sender).send("+14165550100", "sms_account_alerts");

        assertTrue(controller.updateSettings(principal,
                new SmsPreferenceController.UpdateSmsSettings(true)).optedIn());

        verify(sender).send("+14165550100", "sms_account_alerts");
        verify(preferences, never()).updatePreference(principal.getName(), false);
    }

    private void enableDemoSending(String memberPhone, SmsSender sender) {
        AccountService accounts = mock(AccountService.class, RETURNS_DEEP_STUBS);
        when(accounts.current(principal.getName()).phoneNumber()).thenReturn(memberPhone);
        when(preferences.updatePreference(principal.getName(), true))
                .thenReturn(new SmsPreference("member-1", true, Instant.now(), Instant.now()));

        var beans = new StaticListableBeanFactory();
        beans.addBean("accounts", accounts);
        beans.addBean("sender", sender);
        controller = new SmsPreferenceController(preferences,
                beans.getBeanProvider(AccountService.class), beans.getBeanProvider(SmsSender.class),
                true, "+14165550100");
    }
}
