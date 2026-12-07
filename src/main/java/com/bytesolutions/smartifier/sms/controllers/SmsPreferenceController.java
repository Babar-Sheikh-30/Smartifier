package com.bytesolutions.smartifier.sms.controllers;

import com.bytesolutions.smartifier.account.services.AccountService;
import com.bytesolutions.smartifier.sms.providers.SmsSender;
import com.bytesolutions.smartifier.sms.services.SmsPreferenceService;

import java.security.Principal;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/member/sms")
public class SmsPreferenceController {

    private static final Logger log = LoggerFactory.getLogger(SmsPreferenceController.class);

    private final SmsPreferenceService preferences;
    private final AccountService accounts;
    private final SmsSender sender;
    private final boolean sendingEnabled;
    private final String trialRecipient;

    public SmsPreferenceController(SmsPreferenceService preferences) {
        this.preferences = preferences;
        this.accounts = null;
        this.sender = null;
        this.sendingEnabled = false;
        this.trialRecipient = "";
    }

    @Autowired
    public SmsPreferenceController(
            SmsPreferenceService preferences,
            ObjectProvider<AccountService> accounts,
            ObjectProvider<SmsSender> sender,
            @Value("${smartifier.sms.enabled:false}") boolean sendingEnabled,
            @Value("${TWILIO_TEST_TO:}") String trialRecipient) {

        this.preferences = preferences;
        this.accounts = accounts.getIfAvailable();
        this.sender = sender.getIfAvailable();
        this.sendingEnabled = sendingEnabled;
        this.trialRecipient = trialRecipient;
    }

    public record SmsSettings(boolean optedIn) {}

    public record UpdateSmsSettings(@NotNull Boolean optedIn) {}

    @GetMapping
    public SmsSettings getSettings(Principal principal) {
        return new SmsSettings(
                preferences.isOptedIn(principal.getName())
        );
    }

    @PostMapping
    public SmsSettings updateSettings(
            Principal principal,
            @Valid @RequestBody UpdateSmsSettings request) {

        String email = principal.getName();
        boolean sendTrialOnOptIn = sendingEnabled
                && accounts != null
                && sender != null
                && !trialRecipient.isBlank()
                && Boolean.TRUE.equals(request.optedIn())
                && !preferences.isOptedIn(email);

        var updated = preferences.updatePreference(
                email,
                request.optedIn()
        );

        if (sendTrialOnOptIn && updated.optedIn()) {
            sendTrialMessage(email);
        }

        return new SmsSettings(updated.optedIn());
    }

    private void sendTrialMessage(String email) {
        try {
            String phoneNumber = accounts.current(email).phoneNumber();
            if (trialRecipient.equals(phoneNumber)) {
                sender.send(phoneNumber, "sms_account_alerts");
            }
        } catch (RuntimeException exception) {
            log.warn("SMS preference was saved but the demo text could not be sent ({})",
                    exception.getClass().getSimpleName());
        }
    }
}
