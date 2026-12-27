package com.krikbuzz.entity;

import com.krikbuzz.simulator.Delivery;
import jakarta.persistence.*;

@Entity @Table(name = "balls",
    uniqueConstraints = @UniqueConstraint(columnNames = {"match_id", "seq"}),
    indexes = @Index(columnList = "match_id,game,innings,over_no"))
public class Ball {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "match_id") public Match match;
    public long seq;
    public int game, innings;
    @Column(name = "over_no") public int overNo;
    public int runsBat, extras;
    @Column(length = 10) public String extraType;
    public boolean wicket;
    public int totalRuns, totalWickets, legalBalls, target;
    public boolean inningsEnd;
    public String batter, bowler;
    public int striker, nonStriker, nextBatter;
    @Column(length = 300) public String commentary;

    public static Ball of(Match match, long seq, Delivery d) {
        Ball b = new Ball();
        b.match = match; b.seq = seq; b.game = d.game(); b.innings = d.innings(); b.overNo = d.over();
        b.runsBat = d.runsBat(); b.extras = d.extras(); b.extraType = d.extraType(); b.wicket = d.wicket();
        b.totalRuns = d.runs(); b.totalWickets = d.wickets(); b.legalBalls = d.legalBalls(); b.target = d.target();
        b.inningsEnd = d.inningsEnd(); b.batter = d.batter(); b.bowler = d.bowler();
        b.striker = d.striker(); b.nonStriker = d.nonStriker(); b.nextBatter = d.nextBatter();
        return b;
    }
    public Delivery delivery() {
        return new Delivery(game, innings, overNo, runsBat, extras, extraType, wicket, totalRuns, totalWickets,
                legalBalls, target, inningsEnd, batter, bowler, striker, nonStriker, nextBatter);
    }
}
