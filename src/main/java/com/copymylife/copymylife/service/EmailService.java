package com.copymylife.copymylife.service;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;

@Service
public class EmailService {

    @Value("${MAILJET_API_KEY}")
    private String mailjetApiKey;

    @Value("${MAILJET_SECRET_KEY}")
    private String mailjetSecretKey;

    @Value("${MAILJET_SENDER_EMAIL}")
    private String senderEmail;

    @Value("${APP_BASE_URL:http://localhost:8080}")
    private String appBaseUrl;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    public void sendPasswordResetEmail(String toEmail, String token) {

        String resetLink =
                appBaseUrl +
                        "/reset-password.html?token=" +
                        URLEncoder.encode(token, StandardCharsets.UTF_8);

        String emailText =
                "Hello!\n\n" +
                        "We received a request to reset your CopyMyLife password.\n\n" +
                        "Click the link below to reset your password:\n" +
                        resetLink + "\n\n" +
                        "This link expires in 1 hour.\n\n" +
                        "If you did not request this, you can ignore this email.\n\n" +
                        "CopyMyLife";

        send(toEmail, "CopyMyLife - Reset your password", emailText);
    }

    // SEC-03: sent to the new address; the account keeps its old email until this link is opened.
    public void sendEmailChangeConfirmation(String toEmail, String token) {

        String confirmLink =
                appBaseUrl +
                        "/confirm-email.html?token=" +
                        URLEncoder.encode(token, StandardCharsets.UTF_8);

        String emailText =
                "Hello!\n\n" +
                        "Someone asked to use this address as the sign-in email of a CopyMyLife account.\n\n" +
                        "To confirm the change, open this link:\n" +
                        confirmLink + "\n\n" +
                        "This link expires in 30 minutes. Until it is opened, the account keeps its current email.\n\n" +
                        "If you did not ask for this, ignore this email; nothing will change.\n\n" +
                        "CopyMyLife";

        send(toEmail, "CopyMyLife - Confirm your new email", emailText);
    }

    // Sent to the old address once the change is confirmed, so an unexpected change is noticed.
    public void sendEmailChangedNotice(String oldEmail) {

        String emailText =
                "Hello!\n\n" +
                        "The sign-in email of your CopyMyLife account was just changed, and every device was signed out.\n\n" +
                        "If you did not do this, reset your password from the sign-in page and contact us.\n\n" +
                        "CopyMyLife";

        send(oldEmail, "CopyMyLife - Your sign-in email was changed", emailText);
    }

    private void send(String toEmail, String subject, String emailText) {

        String body = """
                {
                  "Messages": [
                    {
                      "From": {
                        "Email": "%s",
                        "Name": "CopyMyLife"
                      },
                      "To": [
                        {
                          "Email": "%s"
                        }
                      ],
                      "Subject": "%s",
                      "TextPart": "%s"
                    }
                  ]
                }
                """.formatted(
                escapeJson(senderEmail),
                escapeJson(toEmail),
                escapeJson(subject),
                escapeJson(emailText)
        );

        String auth = Base64.getEncoder().encodeToString(
                (mailjetApiKey + ":" + mailjetSecretKey)
                        .getBytes(StandardCharsets.UTF_8)
        );

        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create("https://api.mailjet.com/v3.1/send"))
                    .header("Authorization", "Basic " + auth)
                    .header("Content-Type", "application/json")
                    .timeout(Duration.ofSeconds(20))
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();

            HttpResponse<String> response =
                    httpClient.send(
                            request,
                            HttpResponse.BodyHandlers.ofString()
                    );

            if (response.statusCode() < 200 ||
                    response.statusCode() >= 300) {

                // The provider's answer may repeat the address, so only its status is reported.
                throw new IllegalStateException("Mailjet answered " + response.statusCode());
            }

        } catch (IOException e) {
            throw new IllegalStateException("Mailjet could not be reached (" + e.getClass().getSimpleName() + ")", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Sending was interrupted", e);
        }
    }

    private String escapeJson(String value) {
        return value
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r");
    }
}