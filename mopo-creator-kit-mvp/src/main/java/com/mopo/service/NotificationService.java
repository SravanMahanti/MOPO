package com.mopo.service;

import com.mopo.entity.*;
import com.mopo.repository.FanWatchlistRepository;
import com.mopo.repository.NotificationRepository;
import com.mopo.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final FanWatchlistRepository fanWatchlistRepository;

    public NotificationService(NotificationRepository notificationRepository,
                                UserRepository userRepository,
                                FanWatchlistRepository fanWatchlistRepository) {
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
        this.fanWatchlistRepository = fanWatchlistRepository;
    }

    public List<Notification> getRecentNotifications(Long userId) {
        return notificationRepository.findTop20ByUserIdOrderByCreatedAtDesc(userId);
    }

    public List<Notification> getAllNotifications(Long userId) {
        return notificationRepository.findByUserIdOrderByCreatedAtDesc(userId);
    }

    public long getUnreadCount(Long userId) {
        return notificationRepository.countByUserIdAndIsReadFalse(userId);
    }

    @Transactional
    public void markAsRead(Long notificationId, Long userId) {
        notificationRepository.findById(notificationId).ifPresent(n -> {
            if (n.getUser().getId().equals(userId)) {
                n.setIsRead(true);
                notificationRepository.save(n);
            }
        });
    }

    @Transactional
    public int markAllAsRead(Long userId) {
        return notificationRepository.markAllReadByUserId(userId);
    }

    @Transactional
    public void notifyNewPromotion(Promotion promotion) {
        List<User> b2cUsers = userRepository.findAll().stream()
                .filter(u -> u.getRole() == UserRole.B2C_USER)
                .toList();

        for (User user : b2cUsers) {
            notificationRepository.save(new Notification(
                    user,
                    "NEW_PROMOTION",
                    "New Promotion: " + truncate(promotion.getTitle(), 80),
                    promotion.getDescription() != null
                            ? truncate(promotion.getDescription(), 200)
                            : "Check out this new promotion!",
                    "/b2c/promotions/" + promotion.getId(),
                    "fas fa-ticket-alt text-warning"
            ));
        }
    }

    @Transactional
    public void notifyNewFollower(User follower, User target) {
        if (target.getRole() != UserRole.B2C_USER) return;

        notificationRepository.save(new Notification(
                target,
                "NEW_FOLLOWER",
                follower.getName() + " started following you",
                "You have a new follower! Check out their profile.",
                "/b2c/fans/" + follower.getId(),
                "fas fa-user-plus text-info"
        ));
    }

    @Transactional
    public void notifyReleaseReminder(User user, Movie movie) {
        String link = "/b2c/movies/" + movie.getId();
        if (notificationRepository.existsByUserIdAndTypeAndLink(user.getId(), "RELEASE_REMINDER", link)) {
            return;
        }

        long daysUntil = ChronoUnit.DAYS.between(LocalDate.now(), movie.getReleaseDate());
        String timeText = daysUntil <= 0 ? "today" :
                          daysUntil == 1 ? "tomorrow" :
                          "in " + daysUntil + " days";

        notificationRepository.save(new Notification(
                user,
                "RELEASE_REMINDER",
                movie.getTitle() + " releases " + timeText + "!",
                "A movie on your watchlist is releasing soon. Don't miss it!",
                link,
                "fas fa-calendar-check text-success"
        ));
    }

    @Transactional
    public void notifyContestWinner(User user, String contestName, String prizeName) {
        notificationRepository.save(new Notification(
                user,
                "CONTEST_WINNER",
                "You won: " + truncate(contestName, 80),
                "Congratulations! You've won " + truncate(prizeName, 150) + ". Check the details.",
                "/b2c/dashboard",
                "fas fa-trophy text-warning"
        ));
    }

    @Transactional
    public void notifyMovieUpdate(User user, Movie movie, String updateMessage) {
        notificationRepository.save(new Notification(
                user,
                "MOVIE_UPDATE",
                movie.getTitle() + " — Update",
                truncate(updateMessage, 200),
                "/b2c/movies/" + movie.getId(),
                "fas fa-film text-primary"
        ));
    }

    public Map<String, Object> toApiMap(Notification n) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", n.getId());
        map.put("type", n.getType());
        map.put("title", n.getTitle());
        map.put("message", n.getMessage());
        map.put("link", n.getLink());
        map.put("icon", n.getIcon());
        map.put("isRead", n.getIsRead());
        map.put("createdAt", n.getCreatedAt().toString());
        map.put("timeAgo", formatTimeAgo(n.getCreatedAt()));
        return map;
    }

    private String truncate(String s, int maxLen) {
        if (s == null) return "";
        return s.length() <= maxLen ? s : s.substring(0, maxLen - 3) + "...";
    }

    private String formatTimeAgo(LocalDateTime dateTime) {
        long minutes = ChronoUnit.MINUTES.between(dateTime, LocalDateTime.now());
        if (minutes < 1) return "just now";
        if (minutes < 60) return minutes + "m ago";
        long hours = minutes / 60;
        if (hours < 24) return hours + "h ago";
        long days = hours / 24;
        if (days < 7) return days + "d ago";
        long weeks = days / 7;
        if (weeks < 4) return weeks + "w ago";
        return dateTime.toLocalDate().toString();
    }
}
