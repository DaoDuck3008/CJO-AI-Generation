"use client";

import {
  ArrowLeft,
  ArrowRight,
  CalendarClock,
  CheckCircle2,
  ExternalLink,
  FolderCheck,
  FolderPlus,
  Layers3,
  Megaphone,
  Plus,
  Route,
  Save,
  Search,
} from "lucide-react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useMemo, useRef, useState } from "react";
import { toast } from "react-toastify";
import { FlowSteps } from "@/components/admin/FlowSteps";
import {
  defaultScheduleValue,
  JourneyScheduleFields,
  resolveScheduleConfiguration,
  type JourneyScheduleValue,
} from "@/components/journeys/JourneyScheduleFields";
import { Notice } from "@/components/ui/Notice";
import { input, panel, primary, secondary } from "@/components/ui/styles";
import type { JourneyGraph, RecurringFrequency } from "@/lib/api/journeyGraph";
import {
  campaignsApi,
  journeysApi,
  readJourneyProblem,
} from "@/lib/api/journeys";
import { problem } from "@/lib/api/profiles";
import { segmentsApi } from "@/lib/api/segments";
import { formatInstantInTimeZone } from "@/lib/journeyTime";

const stepLabels = ["Campaign", "Journey", "Segment", "Lịch", "Xem lại"];

const frequencyLabels: Record<RecurringFrequency, string> = {
  DAILY: "Hằng ngày",
  WEEKLY: "Hằng tuần",
  MONTHLY: "Hằng tháng",
};

type ResolvedSchedule =
  | { type: "SCHEDULED"; configuration: { startAt: string } }
  | {
      type: "RECURRING";
      configuration: {
        schedules: Array<{ startAt: string; frequency: RecurringFrequency }>;
        endAt: string | null;
      };
    };

export function JourneyWizard({
  initialCampaignId,
}: {
  initialCampaignId?: string;
}) {
  const router = useRouter();
  const client = useQueryClient();
  const stepTarget = useRef<HTMLDivElement>(null);

  const [journeyId] = useState(() => crypto.randomUUID());
  const [starterId] = useState(() => crypto.randomUUID());
  const [step, setStep] = useState(0);

  // Bước 1: Campaign
  const [campaignMode, setCampaignMode] = useState<"existing" | "new">(
    initialCampaignId ? "existing" : "existing",
  );
  const [campaignId, setCampaignId] = useState(initialCampaignId ?? "");
  const [newCampaignName, setNewCampaignName] = useState("");
  const [campaignSearch, setCampaignSearch] = useState("");

  // Bước 2: Journey
  const [journeyName, setJourneyName] = useState("");

  // Bước 3: Segment
  const [segmentIds, setSegmentIds] = useState<number[]>([]);
  const [segmentSearch, setSegmentSearch] = useState("");

  // Bước 4: Lịch
  const [schedule, setSchedule] = useState<JourneyScheduleValue>(() =>
    defaultScheduleValue(),
  );
  const [resolvedSchedule, setResolvedSchedule] =
    useState<ResolvedSchedule | null>(null);
  const [resolvingTime, setResolvingTime] = useState(false);

  // Lỗi theo bước
  const [stepErrors, setStepErrors] = useState<Record<string, string>>({});
  const [offsetOptions, setOffsetOptions] = useState<Record<string, string[]>>(
    {},
  );
  const [submitError, setSubmitError] = useState<string | null>(null);

  const campaigns = useQuery({
    queryKey: ["campaigns", "wizard", campaignSearch],
    queryFn: () =>
      campaignsApi.list({
        q: campaignSearch.trim() || undefined,
        sort: "name_asc",
        page: 1,
        pageSize: 50,
      }),
  });

  const segments = useQuery({
    queryKey: ["segments"],
    queryFn: segmentsApi.list,
  });

  const selectedCampaign = useMemo(
    () => (campaigns.data?.items ?? []).find((c) => c.id === campaignId),
    [campaigns.data, campaignId],
  );

  const selectedSegments = useMemo(() => {
    const idSet = new Set(segmentIds);
    return (segments.data ?? []).filter((s) => idSet.has(s.id));
  }, [segments.data, segmentIds]);

  const filteredSegments = useMemo(() => {
    const q = segmentSearch.trim().toLocaleLowerCase("vi");
    if (!q) return segments.data ?? [];
    return (segments.data ?? []).filter((s) =>
      s.name.toLocaleLowerCase("vi").includes(q),
    );
  }, [segments.data, segmentSearch]);

  const createJourney = useMutation({
    mutationFn: async (graph: JourneyGraph) => {
      try {
        return await journeysApi.create({
          id: journeyId,
          ...(campaignMode === "existing"
            ? { campaignId }
            : { newCampaign: { name: newCampaignName.trim() } }),
          name: journeyName.trim(),
          graph,
        });
      } catch (error) {
        // Nếu mất phản hồi mạng/gateway, tra lại ID đã sinh trước khi cho phép thử lại.
        const existing = await journeysApi.get(journeyId).catch(() => null);
        if (existing) {
          const draft = await journeysApi.getDraft(journeyId);
          return { journey: existing, draft, issues: [] };
        }
        throw error;
      }
    },
    onSuccess: (res) => {
      client.setQueryData(["journey", res.journey.id], res.journey);
      client.setQueryData(["journey-draft", res.draft.journeyId], res.draft);
      void client.invalidateQueries({ queryKey: ["campaigns"] });
      void client.invalidateQueries({
        queryKey: ["campaign-journeys", res.journey.campaignId],
      });
      toast.success("Đã lưu bản nháp Journey");
      router.push(`/journeys/${res.journey.id}`);
    },
    onError: (error) => {
      const detail = readJourneyProblem(error);
      setSubmitError(detail.message);
      toast.error(detail.message);
    },
  });

  function moveStep(next: number) {
    setStepErrors({});
    setSubmitError(null);
    setStep(next);
    stepTarget.current?.focus();
  }

  async function handleNext() {
    setStepErrors({});
    setOffsetOptions({});
    setSubmitError(null);

    if (step === 0) {
      if (campaignMode === "existing" && !campaignId) {
        setStepErrors({ campaignId: "Chọn một Campaign có sẵn." });
        return;
      }
      if (campaignMode === "new" && !newCampaignName.trim()) {
        setStepErrors({ newCampaignName: "Nhập tên Campaign mới." });
        return;
      }
      moveStep(1);
      return;
    }

    if (step === 1) {
      const trimmed = journeyName.trim();
      if (!trimmed) {
        setStepErrors({ journeyName: "Nhập tên Journey." });
        return;
      }
      if (trimmed.length > 160) {
        setStepErrors({ journeyName: "Tên Journey tối đa 160 ký tự." });
        return;
      }
      moveStep(2);
      return;
    }

    if (step === 2) {
      if (segmentIds.length === 0) {
        setStepErrors({ segmentIds: "Chọn ít nhất một Segment." });
        return;
      }
      moveStep(3);
      return;
    }

    if (step === 3) {
      setResolvingTime(true);
      try {
        const result = await resolveScheduleConfiguration(schedule);
        if (!result.ok) {
          const nextErrors: Record<string, string> = {};
          const nextOffsets: Record<string, string[]> = {};
          for (const err of result.errors) {
            nextErrors[err.field] = err.message;
            if (err.availableOffsets) {
              nextOffsets[err.field] = err.availableOffsets;
            }
          }
          setStepErrors(nextErrors);
          setOffsetOptions(nextOffsets);
          return;
        }
        setResolvedSchedule(result.configuration);
        moveStep(4);
      } finally {
        setResolvingTime(false);
      }
    }
  }

  function handleSaveDraft() {
    if (!resolvedSchedule) return;
    setSubmitError(null);
    const starterNode =
      resolvedSchedule.type === "SCHEDULED"
        ? {
            id: starterId,
            type: "SCHEDULED" as const,
            label: "Bắt đầu theo lịch",
            position: { x: 160, y: 120 },
            configuration: resolvedSchedule.configuration,
          }
        : {
            id: starterId,
            type: "RECURRING" as const,
            label: "Bắt đầu định kỳ",
            position: { x: 160, y: 120 },
            configuration: resolvedSchedule.configuration,
          };

    const graph: JourneyGraph = {
      timeZone: schedule.timeZone,
      segmentIds,
      nodes: [starterNode],
      edges: [],
    };
    createJourney.mutate(graph);
  }

  const busy = createJourney.isPending || resolvingTime;

  return (
    <div ref={stepTarget} tabIndex={-1} className="space-y-4">
      <FlowSteps current={step} labels={stepLabels} />

      <div className="grid gap-4 lg:grid-cols-[minmax(0,1fr)_320px] lg:items-start">
        <form
          className={`${panel} space-y-5 p-4 lg:p-6`}
          onSubmit={(event) => {
            event.preventDefault();
            if (step < 4) {
              void handleNext();
            } else {
              handleSaveDraft();
            }
          }}
        >
          <fieldset disabled={busy} className="min-w-0 space-y-4">
            {step === 0 && (
              <div className="space-y-4">
                <div>
                  <h2 className="text-base font-semibold">
                    Chọn hoặc tạo Campaign
                  </h2>
                  <p className="text-sm text-muted">
                    Mỗi Journey thuộc về một Campaign. Chọn Campaign đang có
                    hoặc tạo mới ngay tại đây.
                  </p>
                </div>

                <div className="grid gap-3 sm:grid-cols-2">
                  <button
                    type="button"
                    aria-pressed={campaignMode === "existing"}
                    onClick={() => setCampaignMode("existing")}
                    className={`flex items-start gap-3 rounded-panel border p-3.5 text-left ${
                      campaignMode === "existing"
                        ? "border-primary bg-primary-soft"
                        : "border-line bg-surface hover:bg-canvas"
                    }`}
                  >
                    <span
                      className={`grid size-9 shrink-0 place-items-center rounded-control ${
                        campaignMode === "existing"
                          ? "bg-primary text-white"
                          : "bg-neutral-soft text-neutral"
                      }`}
                    >
                      <FolderCheck size={18} aria-hidden="true" />
                    </span>
                    <span>
                      <span className="block text-sm font-semibold">
                        Campaign có sẵn
                      </span>
                      <span className="mt-0.5 block text-xs text-muted">
                        Gắn Journey vào một Campaign đã tạo.
                      </span>
                    </span>
                  </button>
                  <button
                    type="button"
                    aria-pressed={campaignMode === "new"}
                    onClick={() => setCampaignMode("new")}
                    className={`flex items-start gap-3 rounded-panel border p-3.5 text-left ${
                      campaignMode === "new"
                        ? "border-primary bg-primary-soft"
                        : "border-line bg-surface hover:bg-canvas"
                    }`}
                  >
                    <span
                      className={`grid size-9 shrink-0 place-items-center rounded-control ${
                        campaignMode === "new"
                          ? "bg-primary text-white"
                          : "bg-neutral-soft text-neutral"
                      }`}
                    >
                      <FolderPlus size={18} aria-hidden="true" />
                    </span>
                    <span>
                      <span className="block text-sm font-semibold">
                        Tạo Campaign mới
                      </span>
                      <span className="mt-0.5 block text-xs text-muted">
                        Tạo Campaign và Journey trong cùng một lần lưu.
                      </span>
                    </span>
                  </button>
                </div>

                {campaignMode === "existing" ? (
                  <div className="space-y-3">
                    <label className="grid gap-1 text-sm font-medium">
                      Tìm Campaign
                      <div className="relative">
                        <Search
                          size={15}
                          aria-hidden="true"
                          className="pointer-events-none absolute top-1/2 left-3 -translate-y-1/2 text-muted"
                        />
                        <input
                          type="search"
                          className={`${input} pl-9`}
                          placeholder="Nhập tên Campaign..."
                          value={campaignSearch}
                          onChange={(event) =>
                            setCampaignSearch(event.target.value)
                          }
                        />
                      </div>
                    </label>
                    {campaigns.isPending ? (
                      <p role="status" className="text-sm text-muted">
                        Đang tải danh sách Campaign…
                      </p>
                    ) : campaigns.error ? (
                      <div className="space-y-2">
                        <Notice>{problem(campaigns.error).message}</Notice>
                        <button
                          type="button"
                          className={secondary}
                          onClick={() => void campaigns.refetch()}
                        >
                          Thử lại
                        </button>
                      </div>
                    ) : (
                      <label className="grid gap-1 text-sm font-medium">
                        Campaign *
                        <select
                          className={input}
                          aria-invalid={!!stepErrors.campaignId}
                          value={campaignId}
                          onChange={(event) =>
                            setCampaignId(event.target.value)
                          }
                        >
                          <option value="">Chọn Campaign</option>
                          {(campaigns.data?.items ?? []).map((item) => (
                            <option key={item.id} value={item.id}>
                              {item.name}
                            </option>
                          ))}
                        </select>
                      </label>
                    )}
                    {stepErrors.campaignId && (
                      <p role="alert" className="text-sm text-danger">
                        {stepErrors.campaignId}
                      </p>
                    )}
                  </div>
                ) : (
                  <div className="space-y-2">
                    <label className="grid gap-1 text-sm font-medium">
                      Tên Campaign mới *
                      <input
                        className={input}
                        maxLength={160}
                        placeholder="VD: Nhắc lịch bảo dưỡng Q4"
                        aria-invalid={!!stepErrors.newCampaignName}
                        value={newCampaignName}
                        onChange={(event) =>
                          setNewCampaignName(event.target.value)
                        }
                      />
                    </label>
                    {stepErrors.newCampaignName && (
                      <p role="alert" className="text-sm text-danger">
                        {stepErrors.newCampaignName}
                      </p>
                    )}
                  </div>
                )}
              </div>
            )}

            {step === 1 && (
              <div className="max-w-xl space-y-3">
                <div>
                  <h2 className="text-base font-semibold">Thông tin Journey</h2>
                  <p className="text-sm text-muted">
                    Đặt tên dễ phân biệt cho hành trình chăm sóc khách hàng này.
                  </p>
                </div>
                <label className="grid gap-1 text-sm font-medium">
                  Tên Journey *
                  <input
                    className={input}
                    maxLength={160}
                    placeholder="VD: Nhắc lịch bảo dưỡng định kỳ"
                    aria-invalid={!!stepErrors.journeyName}
                    value={journeyName}
                    onChange={(event) => setJourneyName(event.target.value)}
                  />
                </label>
                {stepErrors.journeyName && (
                  <p role="alert" className="text-sm text-danger">
                    {stepErrors.journeyName}
                  </p>
                )}
              </div>
            )}

            {step === 2 && (
              <div className="space-y-4">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div>
                    <h2 className="text-base font-semibold">
                      Chọn đối tượng mục tiêu (Segment)
                    </h2>
                    <p className="text-sm text-muted">
                      Có thể chọn một hoặc nhiều Segment. Khách khớp ít nhất một
                      Segment sẽ được tính một lần.
                    </p>
                  </div>
                  <Link
                    href="/segments/new"
                    target="_blank"
                    className={secondary}
                  >
                    <Plus size={15} aria-hidden="true" />
                    Tạo Segment mới
                    <ExternalLink size={13} aria-hidden="true" />
                  </Link>
                </div>

                <label className="grid gap-1 text-sm font-medium">
                  Tìm theo tên Segment
                  <div className="relative">
                    <Search
                      size={15}
                      aria-hidden="true"
                      className="pointer-events-none absolute top-1/2 left-3 -translate-y-1/2 text-muted"
                    />
                    <input
                      type="search"
                      className={`${input} pl-9`}
                      placeholder="Nhập tên Segment..."
                      value={segmentSearch}
                      onChange={(event) => setSegmentSearch(event.target.value)}
                    />
                  </div>
                </label>

                {segments.isPending ? (
                  <p role="status" className="text-sm text-muted">
                    Đang tải Segment…
                  </p>
                ) : segments.error ? (
                  <div className="space-y-2">
                    <Notice>{problem(segments.error).message}</Notice>
                    <button
                      type="button"
                      className={secondary}
                      onClick={() => void segments.refetch()}
                    >
                      Thử lại
                    </button>
                  </div>
                ) : filteredSegments.length === 0 ? (
                  <p className="rounded-panel border border-line bg-canvas p-4 text-sm text-muted">
                    {segmentSearch.trim()
                      ? "Không tìm thấy Segment phù hợp."
                      : "Chưa có Segment nào."}
                  </p>
                ) : (
                  <ul className="max-h-80 space-y-2 overflow-y-auto pr-1">
                    {filteredSegments.map((seg) => {
                      const checked = segmentIds.includes(seg.id);
                      return (
                        <li key={seg.id}>
                          <label
                            className={`flex cursor-pointer items-start gap-3 rounded-panel border p-3 transition-colors ${
                              checked
                                ? "border-primary bg-primary-soft"
                                : "border-line bg-surface hover:bg-canvas"
                            }`}
                          >
                            <input
                              type="checkbox"
                              className="mt-0.5 size-4 accent-primary"
                              checked={checked}
                              onChange={(event) => {
                                if (event.target.checked) {
                                  setSegmentIds([...segmentIds, seg.id]);
                                } else {
                                  setSegmentIds(
                                    segmentIds.filter((id) => id !== seg.id),
                                  );
                                }
                              }}
                            />
                            <div className="min-w-0 flex-1">
                              <p className="text-sm font-medium text-foreground">
                                {seg.name}
                              </p>
                              <p className="text-xs text-muted">
                                Khớp{" "}
                                {seg.expression.mode === "ALL"
                                  ? "tất cả"
                                  : "bất kỳ"}{" "}
                                · {seg.expression.conditions.length} điều kiện
                              </p>
                            </div>
                          </label>
                        </li>
                      );
                    })}
                  </ul>
                )}

                {stepErrors.segmentIds && (
                  <p role="alert" className="text-sm text-danger">
                    {stepErrors.segmentIds}
                  </p>
                )}
              </div>
            )}

            {step === 3 && (
              <div className="space-y-4">
                <div>
                  <h2 className="text-base font-semibold">Cấu hình lịch</h2>
                  <p className="text-sm text-muted">
                    Thiết lập lịch khởi chạy cho node Starter của Journey. Có
                    thể chỉnh lại trong canvas ở bước tiếp theo.
                  </p>
                </div>
                <JourneyScheduleFields
                  value={schedule}
                  onChange={(next) => {
                    setSchedule(next);
                    setResolvedSchedule(null);
                  }}
                  errors={stepErrors}
                  offsetOptions={offsetOptions}
                  disabled={busy}
                />
              </div>
            )}

            {step === 4 && (
              <div className="space-y-4">
                <div>
                  <h2 className="text-base font-semibold">
                    Xem lại và lưu bản nháp
                  </h2>
                  <p className="text-sm text-muted">
                    Kiểm tra lại thông tin trước khi lưu bản nháp Journey.
                  </p>
                </div>
                <dl className="divide-y divide-line rounded-panel border border-line bg-canvas text-sm">
                  <div className="grid gap-1 px-4 py-3 sm:grid-cols-[160px_minmax(0,1fr)]">
                    <dt className="text-muted">Campaign</dt>
                    <dd className="font-medium">
                      {campaignMode === "existing"
                        ? (selectedCampaign?.name ?? campaignId)
                        : `${newCampaignName.trim()} (tạo mới)`}
                    </dd>
                  </div>
                  <div className="grid gap-1 px-4 py-3 sm:grid-cols-[160px_minmax(0,1fr)]">
                    <dt className="text-muted">Tên Journey</dt>
                    <dd className="font-medium">{journeyName.trim()}</dd>
                  </div>
                  <div className="grid gap-1 px-4 py-3 sm:grid-cols-[160px_minmax(0,1fr)]">
                    <dt className="text-muted">
                      Segment ({segmentIds.length})
                    </dt>
                    <dd className="flex flex-wrap gap-1.5">
                      {selectedSegments.map((seg) => (
                        <span
                          key={seg.id}
                          className="inline-flex items-center gap-1 rounded-full bg-primary-soft px-2.5 py-0.5 text-xs font-medium text-primary"
                        >
                          <Layers3 size={12} aria-hidden="true" />
                          {seg.name}
                        </span>
                      ))}
                    </dd>
                  </div>
                  <div className="grid gap-1 px-4 py-3 sm:grid-cols-[160px_minmax(0,1fr)]">
                    <dt className="text-muted">Múi giờ</dt>
                    <dd className="font-medium">{schedule.timeZone}</dd>
                  </div>
                  <div className="grid gap-1 px-4 py-3 sm:grid-cols-[160px_minmax(0,1fr)]">
                    <dt className="text-muted">Lịch chạy</dt>
                    <dd className="space-y-1">
                      {resolvedSchedule?.type === "SCHEDULED" ? (
                        <p>
                          Một lần lúc{" "}
                          <strong>
                            {formatInstantInTimeZone(
                              resolvedSchedule.configuration.startAt,
                              schedule.timeZone,
                            )}
                          </strong>
                        </p>
                      ) : resolvedSchedule?.type === "RECURRING" ? (
                        <div className="space-y-1">
                          {resolvedSchedule.configuration.schedules.map(
                            (item, idx) => (
                              <p key={idx}>
                                {frequencyLabels[item.frequency]} từ{" "}
                                <strong>
                                  {formatInstantInTimeZone(
                                    item.startAt,
                                    schedule.timeZone,
                                  )}
                                </strong>
                              </p>
                            ),
                          )}
                          {resolvedSchedule.configuration.endAt && (
                            <p className="text-xs text-muted">
                              Kết thúc lúc{" "}
                              {formatInstantInTimeZone(
                                resolvedSchedule.configuration.endAt,
                                schedule.timeZone,
                              )}
                            </p>
                          )}
                        </div>
                      ) : (
                        "—"
                      )}
                    </dd>
                  </div>
                </dl>
                {submitError && <Notice>{submitError}</Notice>}
              </div>
            )}

            <div className="flex flex-wrap items-center justify-between gap-2 border-t border-line pt-4">
              {step > 0 ? (
                <button
                  type="button"
                  className={secondary}
                  onClick={() => moveStep(step - 1)}
                >
                  <ArrowLeft size={16} aria-hidden="true" />
                  Quay lại
                </button>
              ) : (
                <Link className={secondary} href="/campaigns">
                  <ArrowLeft size={16} aria-hidden="true" />
                  Hủy
                </Link>
              )}

              {step < 4 ? (
                <button type="submit" className={primary}>
                  {resolvingTime ? "Đang kiểm tra giờ…" : "Tiếp theo"}
                  {!resolvingTime && (
                    <ArrowRight size={16} aria-hidden="true" />
                  )}
                </button>
              ) : (
                <button type="submit" className={primary}>
                  <Save size={16} aria-hidden="true" />
                  {createJourney.isPending ? "Đang lưu…" : "Lưu bản nháp"}
                </button>
              )}
            </div>
          </fieldset>
        </form>

        <aside
          aria-label="Tóm tắt thiết lập"
          className={`${panel} space-y-3 p-4 text-sm`}
        >
          <h3 className="flex items-center gap-2 font-semibold">
            <CheckCircle2
              size={16}
              className="text-primary"
              aria-hidden="true"
            />
            Tóm tắt cấu hình
          </h3>
          <div className="space-y-3 text-xs">
            <div className="flex items-start gap-2">
              <Megaphone
                size={15}
                className="mt-0.5 shrink-0 text-muted"
                aria-hidden="true"
              />
              <div className="min-w-0 flex-1">
                <p className="text-muted">Campaign</p>
                <p className="font-medium text-foreground">
                  {campaignMode === "existing"
                    ? (selectedCampaign?.name ?? "Chưa chọn")
                    : newCampaignName.trim() || "Chưa nhập"}
                </p>
              </div>
              {step > 0 && (
                <CheckCircle2
                  size={14}
                  className="mt-0.5 shrink-0 text-success"
                  aria-hidden="true"
                />
              )}
            </div>
            <div className="flex items-start gap-2">
              <Route
                size={15}
                className="mt-0.5 shrink-0 text-muted"
                aria-hidden="true"
              />
              <div className="min-w-0 flex-1">
                <p className="text-muted">Journey</p>
                <p className="font-medium text-foreground">
                  {journeyName.trim() || "Chưa nhập"}
                </p>
              </div>
              {step > 1 && (
                <CheckCircle2
                  size={14}
                  className="mt-0.5 shrink-0 text-success"
                  aria-hidden="true"
                />
              )}
            </div>
            <div className="flex items-start gap-2">
              <Layers3
                size={15}
                className="mt-0.5 shrink-0 text-muted"
                aria-hidden="true"
              />
              <div className="min-w-0 flex-1">
                <p className="text-muted">
                  Segment đã chọn ({selectedSegments.length})
                </p>
                {selectedSegments.length === 0 ? (
                  <p className="text-muted">Chưa chọn Segment nào</p>
                ) : (
                  <ul className="mt-1 space-y-1">
                    {selectedSegments.map((seg) => (
                      <li
                        key={seg.id}
                        className="rounded bg-primary-soft px-2 py-1 font-medium text-primary"
                      >
                        {seg.name}
                      </li>
                    ))}
                  </ul>
                )}
              </div>
              {step > 2 && (
                <CheckCircle2
                  size={14}
                  className="mt-0.5 shrink-0 text-success"
                  aria-hidden="true"
                />
              )}
            </div>
            <div className="flex items-start gap-2">
              <CalendarClock
                size={15}
                className="mt-0.5 shrink-0 text-muted"
                aria-hidden="true"
              />
              <div className="min-w-0 flex-1">
                <p className="text-muted">Lịch và múi giờ</p>
                <p className="font-medium text-foreground">
                  {schedule.starterType === "SCHEDULED"
                    ? "Một lần theo lịch"
                    : `Định kỳ (${schedule.recurringSchedules.length} mốc)`}{" "}
                  · {schedule.timeZone}
                </p>
              </div>
              {step > 3 && (
                <CheckCircle2
                  size={14}
                  className="mt-0.5 shrink-0 text-success"
                  aria-hidden="true"
                />
              )}
            </div>
          </div>
        </aside>
      </div>
    </div>
  );
}
