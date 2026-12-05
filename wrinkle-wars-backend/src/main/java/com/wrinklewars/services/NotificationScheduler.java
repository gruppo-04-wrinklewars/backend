package com.wrinklewars.services;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Reconciles scheduled announcements and expires pending social requests independently of the UI. */
@Component
public class NotificationScheduler {
    private final NotificationService notifications;
    private final SocialService social;
    public NotificationScheduler(NotificationService notifications,SocialService social) { this.notifications=notifications;this.social=social; }
    @Scheduled(fixedDelayString="${ww.notifications.scan-ms:30000}",initialDelayString="${ww.notifications.scan-ms:30000}")
    public void publish() { notifications.publishAnnouncements(); }
    @Scheduled(fixedDelayString="${ww.notifications.scan-ms:30000}",initialDelayString="${ww.notifications.scan-ms:30000}")
    public void expire() { social.expire(); }
}
