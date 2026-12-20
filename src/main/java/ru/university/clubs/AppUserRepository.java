package ru.university.clubs;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AppUserRepository extends JpaRepository<AppUser, Long> {
    Optional<AppUser> findByUsername(String username);

    boolean existsByUsername(String username);

    Optional<AppUser> findByTelegramChatId(Long chatId);

    Optional<AppUser> findByTelegramLinkCode(String code);

    List<AppUser> findAllByOrderByFullNameAsc();
}
