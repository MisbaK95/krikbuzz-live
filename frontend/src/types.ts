export interface Ball {
  type: 'ball'; seq: number; game: number; innings: number; over: number;
  batter: string; bowler: string; runs: number; runsBat: number; extras: number;
  extraType: string | null; wicket: boolean; inningsEnd: boolean; battingTeam: string; result: string | null;
  commentary: string;
  score: { runs: number; wickets: number; overs: string; runRate: number; target: number | null };
}
export interface Row { rank: number; userId: number; name: string; points: number; predictions: number; exact: number }
export interface Chat { type: 'chat'; id: number; name: string; text: string; at: string }
export interface Pick { id: number; game: number; innings: number; over: number; bucket: string; points: number | null }
export interface Summary { type: 'summary'; game: number; innings: number; title: string; highlights: string[]; headline: string | null }
export type Status = 'live' | 'reconnecting' | 'offline';

export interface Batter { name: string; runs: number; balls: number; fours: number; sixes: number; out: boolean; dismissal: string; strikeRate: number }
export interface Bowler { name: string; overs: string; runs: number; wickets: number; economy: number }
export interface Innings {
  innings: number; team: string; runs: number; wickets: number; overs: string; runRate: number; extras: number;
  batting: Batter[]; bowling: Bowler[]; fallOfWickets: string[];
}
export interface Card { game: number; innings: Innings[]; result: string | null }
