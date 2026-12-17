export interface User {
  userId: number;
  username: string;
  role: string;
}

export interface MapNodeDto {
  id: number;
  number?: number;
  title?: string;
  nodeType: string;
  taskType?: string;
  taskConfig?: Record<string, unknown>;
  difficulty: number;
  points: number;
  penaltyConfig?: Record<string, unknown>;
}

export interface MapEdgeDto {
  id: number;
  fromNodeId: number;
  toNodeId: number;
  isBlockable: boolean;
  conditionConfig?: Record<string, unknown>;
}

export interface RouteMapDto {
  id: number;
  title: string;
  isValid: boolean;
  nodes: MapNodeDto[];
  edges: MapEdgeDto[];
}

export interface SessionDto {
  id: number;
  mapId: number;
  teacherId: number;
  roomCode: string;
  durationSec: number;
  weightsConfig?: Record<string, unknown>;
  status: string;
  startedAt?: string;
  endedAt?: string;
}

export interface ParticipantDto {
  id: number;
  displayName: string;
  currentNodeId?: number;
  score: number;
  errorCount: number;
  totalAttempts: number;
  elapsedSec: number;
  finished: boolean;
}

export interface GameplayStateDto {
  participantId: number;
  sessionId: number;
  currentNodeId?: number;
  checkpointNodeId?: number;
  score: number;
  errorCount: number;
  totalAttempts: number;
  correctAttempts: number;
  finished: boolean;
  taskType?: string;
  question?: string;
  options?: string[];
  appliedPenalty?: string | null;
  awaitingRouteChoice?: boolean;
  sessionStatus?: string;
  routeOptions?: MapNodeInfo[];
  mapNodes?: MapNodeInfo[];
  mapEdges?: MapEdgeInfo[];
}

export interface MapNodeInfo {
  nodeId: number;
  number?: number;
  nodeType: string;
  title: string;
}

export interface MapEdgeInfo {
  fromNodeId: number;
  toNodeId: number;
}

export interface RatingEntry {
  place: number;
  displayName: string;
  isGuest: boolean;
  compositeRating?: number;
  score: number;
  errorCount: number;
  totalAttempts: number;
  elapsedSec: number;
  finished: boolean;
}

export interface RatingDto {
  sessionId: number;
  entries: RatingEntry[];
  weights: Record<string, unknown>;
}

export interface AuthResponse {
  token: string;
  role: string;
}

export interface JoinSessionResponse {
  participantId: number;
  guestToken: string;
  roomCode: string;
}
