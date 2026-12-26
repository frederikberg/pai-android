export type SessionStatus = 'pending' | 'active' | 'completed' | 'error' | 'interrupted' | 'deleted';

export type SessionState = 'starting' | 'ready' | 'blocked' | 'attention' | 'closed';

export type TurnState = 'working' | 'done' | 'blocked';

export type DisplayState = 'starting' | 'working' | 'done' | 'blocked' | 'error' | 'closed';

export type BlockerKind =
  | 'trust_prompt'
  | 'trust_prompt_confirmed'
  | 'login_required'
  | 'permission_prompt'
  | 'choice_prompt'
  | 'not_registered'
  | 'unknown';

export interface BlockerOption {
  key: string;
  label: string;
}

export interface Blocker {
  kind: BlockerKind;
  question: string;
  options: BlockerOption[];
}

export type SessionKind =
  | 'conversation' | 'subagent' | 'supervisor' | 'computer' | 'ultrafast';

export interface Session {
  id: string;
  session_type: string;
  model?: string | null;
  live_model?: string | null;
  pending_model?: string | null;
  ultrafast_model?: string | null;
  thinking?: string | null;
  no_memory?: boolean;
  images_as_text?: boolean;
  closed_unexpectedly?: boolean;
  closed_at?: string | null;
  close_reason?: string | null;
  status: SessionStatus;
  state?: SessionState | null;
  blocker?: Blocker | null;
  turn_state?: TurnState | null;
  display_state?: DisplayState | null;
  secret_grantable?: boolean;
  secret_prompt?: SecretPrompt | null;
  title: string | null;
  title_locked?: boolean;
  pinned_at?: string | null;
  hidden_at?: string | null;
  started_by_session_id?: string | null;
  initial_message: string | null;
  session_tokens: number;
  activity_counts?: ActivityCounts | null;
  claude_session_id?: string | null;
  idle_timeout_minutes?: number | null;
  effective_idle_timeout_minutes?: number | null;
  cse_id?: string | null;
  transcript_path?: string | null;
  created_at: string | null;
  updated_at: string | null;
  last_activity_at: string | null;
  working_dir: string | null;
  agent?: string;
  kind?: SessionKind;
  parent_session_id?: string | null;
  subagent_name?: string | null;
  subagent_type?: string | null;
  subagent_model?: string | null;
  subagent_description?: string | null;
  remote_control?: boolean;
  discovered?: boolean;
  source_missing?: boolean;
  git_branch?: string | null;
  claude_version?: string | null;
  project_id?: string | null;
  phase_id?: string | null;
  project_name?: string | null;
  phase_name?: string | null;
  task_id?: string | null;
  read_position_message_id?: number | null;
  read_position_offset_px?: number | null;
  read_position_at_bottom?: boolean | null;
  read_position_saved_at?: string | null;
  transferred_to_session_id?: string | null;
  transferred_at?: string | null;
  namespace?: string | null;
  app?: string | null;
  closed_world?: boolean;
}

export interface SessionSearchResult extends Session {
  score: number | null;
  tier: 1 | 2 | null;
}

export interface Message {
  id: number;
  session_id: string;
  type: 'user' | 'assistant' | 'tool_result' | 'system';
  subtype: string | null;
  outbox_id?: number | null;
  timestamp: string | null;
  content: string | null;
  thinking: string | null;
  tool_calls: ToolCall[] | null;
  tool_result: ToolResult | null;
  hook_summary: HookSummary | null;
  tokens: TokenUsage | null;
  origin?: string | null;
  origin_meta?: Record<string, string> | null;
  notification_marker?: string | null;
  created_at: string | null;
}

export interface ToolCall {
  id: string;
  name: string;
  input: Record<string, unknown>;
}

export interface ToolResult {
  tool_use_id: string;
  tool_name: string;
  content: string;
  is_error: boolean;
  bash_edit_diff?: BashEditDiff;
}

export interface BashEditDiffHunk {
  oldStart: number;
  oldLines: number;
  newStart: number;
  newLines: number;
  lines: string[];
}

export interface BashEditDiffFile {
  filePath: string;
  created?: boolean;
  deleted?: boolean;
  hunks: BashEditDiffHunk[];
}

export interface BashEditDiff {
  files: BashEditDiffFile[];
  moreFiles: number;
  changedFiles?: string[];
  unavailable?: boolean;
  shared?: boolean;
  skipped?: boolean;
}

export interface HookSummary {
  hook_names: string[];
  has_errors: boolean;
  errors: string[];
  prevented_continuation: boolean;
}

export interface TokenUsage {
  input_tokens?: number;
  output_tokens?: number;
  cache_creation_input_tokens?: number;
  cache_read_input_tokens?: number;
  [key: string]: unknown;
}

export interface MessageFindResult {
  message_ids: number[];
  total: number;
  as_of_id: number | null;
  capped: boolean;
}

export interface SessionType {
  id: string;
  name: string;
  icon: string;
  sign?: string | null;
  working_dir?: string;
  shared?: boolean;
}

export interface SkillEntry {
  name: string;
  description: string;
}

export interface SkillListing {
  skills: SkillEntry[];
  updated_at: string | null;
}

export interface DraftAttachment {
  id: string;
  filename: string;
  path: string;
  size: number;
  content_type: string | null;
  state: 'uploading' | 'stored' | 'failed' | 'unclaimed';
  read_as: 'image' | 'text';
  text_state: 'reading' | 'ready' | 'empty' | 'failed' | null;
  text_chars: number;
  created_at: string;
}

export interface ImageText {
  state: 'ready' | 'empty' | 'failed';
  text: string;
}

export interface Draft {
  key: string;
  text: string;
  version: number;
  device_id: string | null;
  session_type: string | null;
  working_dir: string | null;
  model: string | null;
  thinking: string | null;
  no_memory?: boolean;
  updated_at: string | null;
  previous_text: string;
  attachments: DraftAttachment[];
}

export interface DraftWriteResult {
  key: string;
  version: number;
  previous_text: string;
}

export interface DraftDiscardResult {
  key: string;
  version: number | null;
  previous_text: string;
}

export interface FolderFavorite {
  path: string;
  created_at: string | null;
}

export type VoiceSttMode = 'live' | 'batch';

export type VoiceTakeState = 'open' | 'sealed' | 'resolving' | 'done' | 'failed';

export interface UsagePace {
  line_percent: number;
  delta_points: number;
  level: UsagePaceLevel;
  since?: string | null;
  since_reason?: UsagePaceStartReason | null;
  forecast_percent?: number | null;
  full_at?: string | null;
}

export type UsagePaceLevel = 'on_pace' | 'slightly_over' | 'over' | 'far_over';

export interface UsageWindow {
  utilization: number;
  resets_at: string | null;
  pace?: UsagePace | null;
}

export interface ScopedUsageWindow {
  model: string;
  utilization: number;
  resets_at: string | null;
  pace?: UsagePace | null;
}

export interface GuestShare {
  percent: number;
  used_percent: number;
  limit_percent: number;
  forecast_percent: number | null;
  level: UsagePaceLevel;
  resets_at: string;
  source: string | null;
}

export interface GuestUsage {
  share: GuestShare | null;
  plan_alert: Array<'five_hour' | 'seven_day'>;
}

export interface Usage {
  five_hour?: UsageWindow | null;
  seven_day?: UsageWindow | null;
  seven_day_models?: ScopedUsageWindow[];
  reported_at?: string;
  guest?: GuestUsage;
  mistral?: MistralUsage | null;
  guest_mistral?: GuestMistralUsage | null;
}

export interface MistralUsage {
  plan: string | null;
  week: UsageWindow | null;
  month: UsageWindow | null;
  five_hour?: UsageWindow | null;
  payg: boolean | null;
  api_month: UsageWindow | null;
  reported_at: string | null;
  stale: boolean;
  source: 'billing' | 'session' | null;
  guests: { share: GuestShare | null };
}

export interface GuestMistralUsage {
  share: GuestShare | null;
  plan_alert: Array<'week' | 'month'>;
  available: boolean;
  until: string | null;
}

export type MistralOfferReason =
  | 'signed_out'
  | 'not_installed'
  | 'plan_used_up'
  | 'guest_share_used_up';

export interface MistralOffer {
  available: boolean;
  reason: MistralOfferReason | null;
  until: string | null;
}

export interface GuestMistralRefusal {
  code: 'guest_mistral_used_up';
  detail: string;
  until: string | null;
}

export interface GuestCreditShare {
  state: 'ok' | 'warning' | 'economy' | 'paused';
  percent: number;
  level: UsagePaceLevel;
  resets_at: string;
}

export interface GuestCredit {
  enabled: boolean;
  share: GuestCreditShare | null;
}

export interface BrowseResult {
  path: string;
  directories: string[];
  roots: string[];
}

export type SessionEngine = 'claude' | 'hermes' | 'vibe';

export type SessionBilling = 'claude_plan' | 'mistral_plan' | 'api';

export interface VibeAccount {
  signed_in: boolean;
  health?: CredentialHealth | null;
  login?: VibeLogin | null;
  last_error?: string | null;
  checked_at?: string | null;
  signed_in_once?: boolean;
  sign_in_lost?: boolean;
  plan_models?: string[];
  plan: string | null;
  month_pct: number | null;
  month_resets_at: string | null;
  week_pct: number | null;
  week_resets_at: string | null;
  payg: boolean | null;
  reported_at: string | null;
  signed_in_at?: string | null;
}

export interface SessionModelInfo {
  id: string;
  effort_levels: string[];
  label: string;
  engine: SessionEngine;
  needs_claude?: boolean;
  can_compact?: boolean;
  can_fork?: boolean;
  no_memory_ok?: boolean;
  billing?: SessionBilling;
  session_types?: string[] | null;
  model_id?: string | null;
  version_label?: string | null;
  badge_label?: string;
  payer?: string;
  payer_label?: string;
  payer_tag?: string | null;
  preview?: boolean;
  preview_note?: string | null;
}

export interface SessionModelGroup {
  engine: SessionEngine;
  label: string;
  caption: string;
}

export interface SessionModelsResponse {
  models: SessionModelInfo[];
  groups?: SessionModelGroup[];
  mistral_offer?: MistralOffer;
  start?: SessionStartChoice;
  default_model?: string | null;
  fast_default_model: string;
  fast_default_thinking: string;
  ultrafast: ApiSessionCatalog;
  vibe_account?: VibeAccount | null;
}

export interface ApiSessionModelInfo {
  id: string;
  provider: string;
  label: string;
  hint: string | null;
  effort_levels: string[];
  payer?: string;
  payer_label?: string;
  payer_tag?: string | null;
  vision?: boolean;
  preview?: boolean;
  preview_note?: string | null;
}

export interface ApiSessionGroup {
  payer: string;
  label: string;
}

export interface ApiSessionCatalog {
  default_model: string;
  default_thinking: string;
  models: ApiSessionModelInfo[];
  groups?: ApiSessionGroup[];
}

export interface SecretPrompt {
  at: string;
  names: string[];
  vault4: string[];
  reason: string | null;
}

export interface ActivityCounts {
  agents: number;
  tasks: number;
}

export interface SseInitEvent {
  entries: Message[];
  cursor: number | null;
  has_more: boolean;
  session_tokens: number | null;
  hermes_spend?: HermesSpend | null;
}

export interface SseBatchEvent {
  entries: Message[];
  session_tokens: number | null;
  hermes_spend?: HermesSpend | null;
}

export interface PendingSend {
  id: number;
  text: string;
  held?: boolean;
  take_id?: string | null;
}

export interface SseStatusEvent {
  status: SessionStatus;
  state?: SessionState | null;
  blocker?: Blocker | null;
  turn_state?: TurnState | null;
  display_state?: DisplayState | null;
  secret_grantable?: boolean;
  secret_prompt?: SecretPrompt | null;
  activity_counts?: ActivityCounts | null;
  model?: string | null;
  live_model?: string | null;
  pending_model?: string | null;
  ultrafast_model?: string | null;
  thinking?: string | null;
  no_memory?: boolean;
  images_as_text?: boolean;
  closed_unexpectedly?: boolean;
  closed_at?: string | null;
  close_reason?: string | null;
  transferred_to_session_id?: string | null;
  transferred_at?: string | null;
  queued?: number;
  queued_texts?: string[];
  pending_sends?: PendingSend[];
  last_error?: string | null;
}

export interface SseProcessingEvent {
  processing: boolean;
  elapsed: number;
}

export interface PostMessageResponse {
  session_id: string;
  message_id: number;
  duplicate?: boolean;
  draft_version?: number | null;
  withdrawn?: boolean;
  text_in_draft?: boolean;
  held?: boolean;
  take_state?: VoiceTakeState;
}

export interface CancelResponse {
  status: 'cancelled';
}

export interface ForkResponse {
  status: 'cloned' | 'reset';
  session: Session;
  launch_error: string | null;
  removed: number;
}

export interface CloseResponse {
  status: 'closed' | 'already_closed' | 'close_error';
  detail?: string;
}

export interface WithdrawnSend extends PendingSend {
  client_message_id: string | null;
}

export interface WithdrawPendingResponse {
  withdrawn: WithdrawnSend[];
  already_delivered: number[];
  unresolved: number[];
  withdrawn_client_ids: string[];
  delivered_client_ids: string[];
  draft_version: number;
}

export interface SetSessionModelResponse {
  model: string;
  applied: 'now' | 'next_launch';
}

export interface MoveToBackgroundResponse {
  status: 'nothing_running' | 'moved' | 'refused' | 'unavailable' | 'not_applicable';
  moved: string[];
  not_moved: string[];
  reason?: string;
}

export interface SubagentControls {
  can_nudge: boolean;
  can_interrupt: boolean;
  can_resume_after_interrupt: boolean;
  agent_state: 'running' | 'idle' | 'stopped' | 'cancelled' | 'unknown';
  message_lands: SubagentMessageLands | null;
  reason: string | null;
}

export type SubagentMessageLands = 'next_tool_round' | 'end_of_turn' | 'now';

export type SubagentNudgeState =
  | 'queued' | 'stopped' | 'relayed' | 'delivered' | 'failed' | 'withdrawn';

export interface SubagentNudge {
  id: string;
  kind: 'message' | 'interrupt';
  text: string;
  state: SubagentNudgeState;
  lands: SubagentMessageLands | null;
  error: string | null;
  reworded: boolean;
  created_at: string;
}

export interface SubagentControlsResponse {
  controls: SubagentControls;
  nudges: SubagentNudge[];
}

export interface ResumeResponse {
  status: 'resumed' | 'already_running' | 'refused';
  detail?: string;
  session?: Session;
}

export interface DeleteResponse {
  status: 'deleted' | 'already_deleted';
}

export interface AnswerBlockerResponse {
  status: 'ok' | 'no_blocker' | 'error';
  detail?: string;
}

export type NotificationKind = 'agent' | 'alert' | 'reminder' | 'todo' | 'report';

export interface PaiNotification {
  id: string;
  kind: NotificationKind;
  title: string;
  body: string;
  created_at: string;
  read_at: string | null;
  session_id: string | null;
  session_title: string | null;
  anchor: { message_id: number } | null;
  alert: {
    id: string | null;
    key: string;
    severity: string;
    source: string;
    transition: 'raised' | 'cleared';
    active: boolean;
  } | null;
  task_id: string | null;
  task_name: string | null;
  run_slug: string | null;
  reminder_id?: string | null;
  reminder_name?: string | null;
  user_id?: string | null;
  report_id?: string | null;
  todo_id?: string | null;
  channel?: string;
  url?: string | null;
}

export interface NotificationsResponse {
  unread: number;
  unread_by_channel?: UnreadByChannel;
  has_more: boolean;
  notifications: PaiNotification[];
}

export interface NotificationSummary {
  unread: number;
  unread_by_channel?: UnreadByChannel;
}

export interface NotificationsReadResponse {
  marked: number;
  ids?: string[];
}

export interface NotificationsReadAllBody {
  all: true;
  channel?: string;
  scheduled?: 'only' | 'exclude';
}

export interface SseNotificationEvent {
  notification: PaiNotification;
  unread: number;
  unread_by_channel?: UnreadByChannel;
  in_use: boolean;
  return_window_s: number;
}

export interface SseNotificationReadEvent {
  unread: number;
  unread_by_channel?: UnreadByChannel;
}

export interface DynamicReport {
  id: string;
  title: string;
  session_id: string | null;
  session_title: string | null;
  owner: OpenItemOwner;
  writer_session_id: string | null;
  writer_session_title: string | null;
  archived: boolean;
  namespace: string | null;
  url: string;
  answers?: Record<string, unknown>;
  decisions: { answered: number; total: number };
  created_at: string;
  updated_at: string;
  kind: DynamicReportKind;
  format: DynamicReportFormat;
  slug: string | null;
  family: string | null;
  summary: string | null;
  version: number;
  unread: boolean;
  read_at: string | null;
  read_minutes: number;
  open_items: { decisions: number; acts: number };
  items?: ReportItem[];
  seen?: string[] | null;
}

export type DynamicReportKind = 'session' | 'pai';

export type DynamicReportFormat = 'page' | 'content' | 'markdown';

export type ReportItemKind = 'decision' | 'act' | 'topic';

export interface ReportItem {
  key: string;
  kind: ReportItemKind;
  title: string;
  detail: string;
  item: OpenItem | null;
  state: ReportItemState;
  pick: string | null;
  decision: Decision | null;
  todo_id: string | null;
  vote: -1 | 0 | 1;
  present: boolean;
  updated_at: string;
}

export interface ReportFacets {
  unread: number;
  archived: number;
  kinds: { session: number; pai: number };
  families: { family: string; total: number; unread: number }[];
}

export type OpenItemKind = 'decision' | 'act';

export type OpenItemState =
  | 'open' | 'answered' | 'withdrawn' | 'moved' | 'dismissed' | 'todo' | 'expired';

export interface OpenItemOwner {
  kind: 'session' | 'new' | 'none';
  session_id: string | null;
  session_title: string | null;
  session_state: string | null;
  task_name: string | null;
  last_activity_at: string | null;
}

export interface OpenItemReport {
  id: string;
  title: string;
  created_at: string;
}

export interface OpenItem {
  id: string;
  kind: OpenItemKind;
  label: string | null;
  number: number | null;
  title: string;
  context: string;
  recommendation: string;
  options: string[];
  blocks: boolean;
  state: OpenItemState;
  answer: string | null;
  pick: string | null;
  picked_at: string | null;
  todo_id: string | null;
  owner: OpenItemOwner;
  namespace: string | null;
  came_from: { session_id: string; session_title: string | null } | null;
  report: OpenItemReport | null;
  report_key: string | null;
  moved_to: DecisionMovedTo | null;
  message_id: number | null;
  message_position: number | null;
  created_at: string;
  updated_at: string;
  resolved_at: string | null;
}

export interface OpenItemCounts {
  decisions: number;
  acts: number;
}

export interface OpenItemsResponse {
  items: OpenItem[];
  counts: OpenItemCounts;
}

export interface DecisionMovedTo {
  session_id: string | null;
  session_title: string | null;
  number: number | null;
}

export interface SignIn {
  id: string;
  kind: 'app' | 'browser' | 'machine';
  name: string | null;
  client_id: string | null;
  user_id: string | null;
  display_name: string | null;
  user_agent: string | null;
  first_seen_at: string;
  last_seen_at: string;
  revoked_at: string | null;
  active: boolean;
  current: boolean;
  agent_slug: string | null;
}

export interface PushDeviceSleep {
  start: string;
  end: string;
  tz: string;
  active: boolean;
  skip_until: string | null;
}

export interface PushDevice {
  id: string;
  kind: 'iphone' | 'browser' | 'android';
  name: string;
  this_device: boolean;
  paused_until: string | null;
  sleep: PushDeviceSleep | null;
  sleep_skip_until: string | null;
  muted_channels: string[];
  last_success_at: string | null;
}

export interface PushDevicePatch {
  paused_until?: string | null;
  muted_channels?: string[];
}

export interface WebPushSubscriptionSummary {
  id: string;
  user_agent: string;
  created_at: string;
  last_seen_at: string;
  last_success_at: string | null;
}

export interface WebPushPayload {
  title: string;
  body: string;
  url: string;
  tag: string;
  channel: string;
  pushed_in_use: boolean;
  notification_id?: string;
  session_id?: string | null;
  unread?: number;
  alarm_id?: string;
}

export interface WebPushSubscriptionCreated {
  id: string;
}

export interface WebPushTestResult {
  delivered: number;
  failed: number;
  removed: number;
}

export type ClaudeLoginState = 'awaiting_code' | 'verifying';

export interface ClaudeLogin {
  id: string;
  url: string;
  state: ClaudeLoginState;
  started_at: number;
}

export type CredentialHealth = 'ok' | 'rejected' | 'signed_out';

export interface ClaudeAuth {
  known: boolean;
  logged_in?: boolean;
  health?: CredentialHealth;
  rejected_since?: number | null;
  subscription?: string | null;
  access_expires_at?: number | null;
  refresh_expires_at?: number | null;
  login?: ClaudeLogin | null;
  last_error?: string | null;
  reported_at?: string;
}

export type UserRole = 'owner' | 'guest';

export interface NamespaceSummary {
  slug: string;
  display_name: string;
}

export interface MeResponse {
  identity: string;
  role: UserRole;
  user_id: string | null;
  display_name: string | null;
  allowed_session_ids: string[];
  namespaces: NamespaceSummary[];
}

export interface HelpEntry {
  id: string;
  name: string;
  text: string;
  symbol: string | null;
  app: string | null;
}

export interface HelpGuideStep {
  id: string;
  title: string;
  text: string;
  symbol: string | null;
  entries: HelpEntry[];
}

export interface HelpSection {
  id: string;
  title: string;
  lead: string;
  entries: HelpEntry[];
}

export interface HelpDocument {
  guide: HelpGuideStep[];
  sections: HelpSection[];
}

export type SettingScope = 'person' | 'instance';

export type SettingKind = 'bool' | 'int' | 'float' | 'enum' | 'string' | 'string_list' | 'json' | 'uuid';

export interface SettingSchema {
  scope: SettingScope;
  kind: SettingKind;
  default: SettingValue;
  min: number | null;
  max: number | null;
  step: number | null;
  choices: string[] | null;
  max_len: number | null;
  max_items: number | null;
  item_max_len: number | null;
  item_max_words: number | null;
  nullable: boolean;
  owner_only: boolean;
  ui: boolean;
  affects_guests: boolean;
  label: string;
  help: string;
  warning: string | null;
}

export interface NotificationKindInfo {
  id: string;
  label: string;
  help: string;
  everywhere_key: string;
  mail_key: string | null;
  pushed_in_use: boolean;
  in_feed: boolean;
  kinds: NotificationKind[];
  reaches: PushDevice['kind'][];
}

export interface SettingsResponse {
  schema: Record<string, SettingSchema>;
  person: PersonSettingValues & Record<string, SettingValue>;
  instance: (InstanceSettingValues & Record<string, SettingValue>) | null;
  notification_kinds: NotificationKindInfo[];
}

export interface PersonSettingValues {
  recording_mode: VoiceSttMode;
  stt_language: string | null;
  stt_no_verbatim: boolean;
  stt_batch_pause_s: number | null;
  stt_keyterms: string[];
  call_stt_keyterms?: string[];
  playback_voice_id: string | null;
  playback_speed: number;
  call_voice_id?: string | null;
  call_speed?: number;
  computer_voice_id?: string | null;
  computer_speed?: number;
  computer_turn_mode?: 'auto' | 'turn';
  computer_turn_preset?: string;
  computer_turn_tunables?: ComputerTurnTunables | null;
  notify_sessions: boolean;
  notify_alerts?: boolean;
  notify_todos: boolean;
  notify_reports: boolean;
  notify_reminders?: boolean;
  notify_alarm: boolean;
  mail_sessions: boolean;
  mail_alerts?: boolean;
  mail_address?: string | null;
  alarm_ring_interval_s: number;
  alarm_ring_duration_s: number;
  location_sign_in_id: string | null;
  app_order: string[];
  start_model?: string | null;
  start_thinking?: string | null;
}

export interface SettingRefusal {
  key: string | null;
  message: string;
}

export interface PlaybackSegment {
  index: number;
  chars: number;
  est_ms: number;
  duration_ms: number | null;
  ready: boolean;
  provider: string | null;
}

export interface PlaybackUsage {
  chars_used: number;
  daily_char_cap: number | null;
  resets_at: string;
}

export interface PlaybackManifest {
  message_id: number;
  voice_id: string | null;
  model: string;
  segments: PlaybackSegment[];
  usage: PlaybackUsage;
}

export interface PlaybackVoices {
  model: string;
  voices: PlaybackVoiceChoice[];
  default_voice_id: string;
  builtin_voice_id: string;
}

export interface PlaybackVoiceChoice {
  voice_id: string;
  name: string;
  language: string | null;
  gender: string | null;
}

export interface ArcSseEvent {
  spec_uuid: string;
}

export interface DraftSseEvent {
  key: string;
}

export type AlarmSource = 'web' | 'ios' | 'android' | 'watch';

export interface Alarm {
  id: string;
  name: string;
  fire_at: string;
  created_at: string;
  source: AlarmSource;
}

export interface RingingAlarm {
  id: string;
  name: string;
  fire_at: string;
  started_at: string;
  ends_at: string;
}

export interface AlarmState {
  alarms: Alarm[];
  ringing: RingingAlarm[];
  server_time: string;
}

export interface AlarmCreate {
  fire_at: string;
  name?: string;
  source: 'web' | 'ios' | 'android';
}

export interface WatchKey {
  id: string;
  name: string;
  hint: string;
  created_at: string;
  last_used_at: string | null;
}

export interface WatchKeyCreated {
  id: string;
  name: string;
  key: string;
}

export type LocationSource = 'ios' | 'web' | 'android';

export interface StoredLocation {
  lat: number;
  lon: number;
  place: string | null;
  recorded_at: string;
  accuracy_m: number | null;
  source: LocationSource;
}

export type LocationPointKind =
  | 'fix' | 'visit_arrive' | 'visit_depart' | 'region_enter' | 'region_exit';

export interface LocationPointReport {
  lat: number;
  lon: number;
  accuracy_m?: number;
  recorded_at: string;
  kind?: LocationPointKind;
  place_id?: string;
  locality?: string;
}

export interface LocationPointsRequest {
  source: LocationSource;
  points: LocationPointReport[];
}

export interface LocationPointsAnswer {
  stored: number;
  merged: number;
  rejected: number;
  history: boolean;
  places_version: string | null;
}

export type WeatherVerdict = 'rain' | 'maybe' | 'unlikely' | 'dry' | 'unknown';

export type WeatherReason = 'no_location' | 'source_unavailable';

export interface WeatherNow {
  chance: number | null;
  verdict: WeatherVerdict;
  raining_now: boolean;
  starts_at: string | null;
  ends_at: string | null;
  nearest_km: number | null;
  direction: 'N' | 'NE' | 'E' | 'SE' | 'S' | 'SW' | 'W' | 'NW' | null;
  trend: 'approaching' | 'passing' | 'leaving' | null;
  method: 'radar' | 'forecast';
  reason: WeatherReason | null;
}

export type WeatherIntensity = 'none' | 'light' | 'moderate' | 'heavy';

export interface WeatherHour {
  start: string;
  chance: number;
  precipitation_mm: number | null;
  intensity: WeatherIntensity;
}

export interface WeatherLater {
  chance: number | null;
  verdict: WeatherVerdict;
  at: string | null;
  method: 'radar+forecast' | 'forecast';
  reason: WeatherReason | null;
  hours: WeatherHour[];
  heaviest_at: string | null;
  total_mm: number | null;
}

export type WeatherSymbol = 'clear' | 'partly' | 'cloudy' | 'fog' | 'rain' | 'sleet' | 'snow' | 'thunder';

export interface WeatherConditionsHour {
  start: string;
  temp: number;
  symbol: WeatherSymbol;
  night: boolean;
  uv: number | null;
}

export interface WeatherUv {
  now: number;
  peak: number;
  peak_at: string | null;
}

export interface WeatherDay {
  date: string;
  symbol: WeatherSymbol;
  temp_max: number;
  temp_min: number;
  chance: number | null;
}

export interface WeatherConditions {
  reason: WeatherReason | null;
  symbol: WeatherSymbol | null;
  night: boolean;
  temp_now: number | null;
  temp_min: number | null;
  temp_max: number | null;
  hours: WeatherConditionsHour[];
  uv: WeatherUv | null;
  days: WeatherDay[];
}

export interface WeatherAnswer {
  location: StoredLocation | null;
  computed_at: string;
  now: WeatherNow;
  later: WeatherLater;
  radar_picture_at: string | null;
  attribution: string;
  conditions: WeatherConditions;
}

