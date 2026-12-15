package com.safesense.repository;

import com.safesense.model.GuardianContact;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface GuardianContactRepository extends JpaRepository<GuardianContact, Long> {

    @Query("select g from GuardianContact g left join fetch g.linkedUser where g.owner.id = :ownerId order by g.createdAt asc")
    List<GuardianContact> findByOwnerIdWithLinkedUser(@Param("ownerId") Long ownerId);

    List<GuardianContact> findByEmailIgnoreCase(String email);

    Optional<GuardianContact> findByIdAndOwnerId(Long id, Long ownerId);

    long countByOwnerId(Long ownerId);

    @Query("select g from GuardianContact g join fetch g.owner where g.telegramLinkCode = :code")
    Optional<GuardianContact> findByTelegramLinkCode(@Param("code") String code);

    @Query("select g from GuardianContact g join fetch g.owner where g.telegramChatId = :chatId")
    List<GuardianContact> findByTelegramChatId(@Param("chatId") Long chatId);
}
