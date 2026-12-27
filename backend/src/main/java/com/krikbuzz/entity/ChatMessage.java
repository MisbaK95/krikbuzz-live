package com.krikbuzz.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity @Table(name = "chat_messages", indexes = @Index(columnList = "match_id,id"))
public class ChatMessage {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "user_id") public User user;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "match_id") public Match match;
    public String userName;
    @Column(nullable = false, length = 300) public String text;
    public Instant createdAt = Instant.now();
}
