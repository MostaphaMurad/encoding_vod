package com.encodingvod.service;

import com.encodingvod.config.AppProperties;
import com.encodingvod.model.User;
import com.encodingvod.model.Video;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class EmailNotificationService {

    private final JavaMailSender mailSender;
    private final AppProperties appProperties;

    @Async
    public void sendEncodingComplete(User user, Video video) {
        String subject = "✅ Encoding Complete: " + video.getTitle();
        String html = """
            <html><body style="font-family:Arial,sans-serif;background:#0f0f0f;color:#e0e0e0;padding:32px">
              <div style="max-width:600px;margin:0 auto;background:#1a1a2e;border-radius:16px;padding:32px;border:1px solid #7c3aed">
                <h1 style="color:#a78bfa;margin-bottom:8px">🎬 Encoding Complete!</h1>
                <p style="color:#94a3b8">Hi <strong style="color:#e0e0e0">%s</strong>, your video is ready to stream.</p>
                <div style="background:#0f0f23;border-radius:12px;padding:20px;margin:24px 0">
                  <p style="margin:4px 0"><strong style="color:#a78bfa">Title:</strong> %s</p>
                  <p style="margin:4px 0"><strong style="color:#a78bfa">Video ID:</strong> %s</p>
                  <p style="margin:4px 0"><strong style="color:#a78bfa">Duration:</strong> %.0f seconds</p>
                </div>
                <a href="%s/player.html?v=%s"
                   style="display:inline-block;background:linear-gradient(135deg,#7c3aed,#a78bfa);color:#fff;
                          padding:14px 28px;border-radius:8px;text-decoration:none;font-weight:bold;font-size:16px">
                  ▶ Watch Now
                </a>
                <p style="color:#475569;font-size:12px;margin-top:24px">
                  This message was sent by the Encoding VOD platform.
                </p>
              </div>
            </body></html>
            """.formatted(
                user.getName(), video.getTitle(), video.getId(),
                video.getDurationSeconds() != null ? video.getDurationSeconds() : 0.0,
                appProperties.getBaseUrl(), video.getId());

        sendHtml(user.getEmail(), subject, html);
    }

    @Async
    public void sendEncodingFailed(User user, Video video, String error) {
        String subject = "❌ Encoding Failed: " + video.getTitle();
        String html = """
            <html><body style="font-family:Arial,sans-serif;background:#0f0f0f;color:#e0e0e0;padding:32px">
              <div style="max-width:600px;margin:0 auto;background:#1a1a2e;border-radius:16px;padding:32px;border:1px solid #ef4444">
                <h1 style="color:#f87171;margin-bottom:8px">❌ Encoding Failed</h1>
                <p style="color:#94a3b8">Hi <strong style="color:#e0e0e0">%s</strong>, unfortunately your video could not be encoded.</p>
                <div style="background:#0f0f23;border-radius:12px;padding:20px;margin:24px 0">
                  <p style="margin:4px 0"><strong style="color:#f87171">Title:</strong> %s</p>
                  <p style="margin:4px 0"><strong style="color:#f87171">Video ID:</strong> %s</p>
                  <p style="margin:4px 0"><strong style="color:#f87171">Error:</strong> %s</p>
                </div>
                <p style="color:#94a3b8">You can retry encoding via the API: <code>POST /api/jobs/{id}/retry</code></p>
              </div>
            </body></html>
            """.formatted(user.getName(), video.getTitle(), video.getId(),
                error != null ? error : "Unknown error");

        sendHtml(user.getEmail(), subject, html);
    }

    private void sendHtml(String to, String subject, String html) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(appProperties.getFromEmail());
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(html, true);
            mailSender.send(message);
            log.info("Email sent to {} subject='{}'", to, subject);
        } catch (MessagingException e) {
            log.error("Failed to send email to {}: {}", to, e.getMessage());
        }
    }
}
