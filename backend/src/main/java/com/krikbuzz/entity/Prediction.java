package com.krikbuzz.entity;

import jakarta.persistence.*;

@Entity @Table(name = "predictions",
    uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "match_id", "game", "innings", "over_no"}),
    indexes = @Index(columnList = "match_id,game,innings,over_no"))
public class Prediction {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "user_id") public User user;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "match_id") public Match match;
    public int game, innings;
    @Column(name = "over_no") public int overNo;
    @Column(nullable = false, length = 5) public String bucket;
    public Integer points;
}
