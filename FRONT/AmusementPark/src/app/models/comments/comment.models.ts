import { LocalizedItem } from '@app/models/shared/localized-item';

export type CommentTargetType = 'Park' | 'ParkItem';
export type CommentAuthorRole = 'Admin' | 'Moderator' | 'User';

export interface PublicComment {
  id: string;
  targetType: CommentTargetType;
  targetId: string;
  authorDisplayName: string;
  authorAvatarUrl: string | null;
  authorRole: CommentAuthorRole;
  bodies: LocalizedItem<string>[];
  isOfficial: boolean;
  canUpdate: boolean;
  canDelete: boolean;
  revision: number;
  createdAtUtc: string;
  updatedAtUtc: string;
}

export interface CommentSummary {
  targetType: CommentTargetType;
  targetId: string;
  commentCount: number;
  languageCode: string;
  languageCommentCount: number;
  officialComment: PublicComment | null;
}

export interface CommentThread {
  targetType: CommentTargetType;
  targetId: string;
  targetName: string;
  parkId: string;
  parkName: string | null;
  targetImageId?: string | null;
  comments: PublicComment[];
}

export interface CreateCommentRequest {
  targetType: CommentTargetType;
  targetId: string;
  bodies: LocalizedItem<string>[];
  isOfficial: boolean;
}

export interface UpdateCommentRequest {
  id: string;
  bodies: LocalizedItem<string>[];
  isOfficial: boolean;
  revision: number;
}
