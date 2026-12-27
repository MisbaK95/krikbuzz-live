package com.krikbuzz.entity;

import jakarta.persistence.*;

@Entity @Table(name = "matches")
public class Match {
    @Id @Column(length = 40) public String id;
    public String title;
    public String teamA;
    public String teamB;
}
