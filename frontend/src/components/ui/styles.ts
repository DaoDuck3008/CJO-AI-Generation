export const primary =
  "inline-flex min-h-9 items-center justify-center gap-2 rounded-control border border-primary bg-primary px-3 text-sm font-medium text-white hover:border-primary-hover hover:bg-primary-hover disabled:cursor-not-allowed disabled:opacity-50";

export const secondary =
  "inline-flex min-h-9 items-center justify-center gap-2 rounded-control border border-line bg-surface px-3 text-sm font-medium text-foreground hover:bg-canvas disabled:cursor-not-allowed disabled:opacity-50";

export const input =
  "min-h-9 w-full rounded-control border border-control bg-surface px-3 text-sm text-foreground placeholder:text-muted focus:border-primary";

export const cell = "border-b border-line px-4 py-3 text-left align-middle";

export const panel = "rounded-panel border border-line bg-surface";

export const iconButton =
  "inline-flex size-8 shrink-0 items-center justify-center rounded-control text-muted hover:bg-neutral-soft hover:text-foreground disabled:cursor-not-allowed disabled:opacity-50";

/** Nút vuông có viền, chỉ chứa icon. Không ghép với secondary vì padding sẽ bóp icon. */
export const squareButton =
  "relative inline-flex size-9 shrink-0 items-center justify-center rounded-control border border-line bg-surface text-foreground hover:bg-canvas disabled:cursor-not-allowed disabled:opacity-50";
