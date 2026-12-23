import { ArrowRight, ArrowUp, GitBranchPlus, Plus, Trash2 } from "lucide-react";
import { input, panel, secondary, squareButton } from "@/components/ui/styles";
import { fieldLabels, profileApi } from "@/lib/api/profiles";
import { operators, type Condition, type Operator } from "@/lib/api/segments";
import { useQuery } from "@tanstack/react-query";
import {
  waitUnits,
  interactionEventTypes,
  sendStatuses,
  type JourneyNode,
} from "@/lib/api/journeyGraph";
import { channelApi } from "@/lib/api/channelResources";

export function NodeFields({
  node,
  update,
  removePath,
}: {
  node: JourneyNode;
  update: (node: JourneyNode) => void;
  removePath: (id: string) => void;
}) {
  const channel =
    node.type === "EMAIL" || node.type === "ZNS" ? node.type : null;
  const connections = useQuery({
    queryKey: ["journey-connections"],
    queryFn: channelApi.connections,
    enabled: !!channel,
  });
  const templates = useQuery({
    queryKey: ["journey-templates", channel],
    queryFn: () => channelApi.templates(channel!),
    enabled: !!channel,
  });
  const fields = useQuery({
    queryKey: ["journey-fields"],
    queryFn: profileApi.fields,
    enabled: node.type === "CHECK_CONDITION" || !!channel,
  });
  const send =
    node.type === "EMAIL" || node.type === "ZNS" ? node.configuration : null;
  const pinned = useQuery({
    queryKey: [
      "journey-pinned-template",
      send?.templateId,
      send?.templateVersion,
    ],
    queryFn: () =>
      channelApi.template(send!.templateId!, send!.templateVersion!),
    enabled: Boolean(send?.templateId && send?.templateVersion),
  });
  switch (node.type) {
    case "WAIT_DURATION":
      return (
        <div className="grid gap-3 sm:grid-cols-2">
          <label className="grid min-w-0 gap-1.5">
            Số đơn vị chờ{" "}
            <input
              className={input}
              type="number"
              min={1}
              step={1}
              value={node.configuration.amount ?? ""}
              onChange={(event) =>
                update({
                  ...node,
                  configuration: {
                    ...node.configuration,
                    amount: event.target.value
                      ? event.target.valueAsNumber
                      : null,
                  },
                })
              }
            />
          </label>
          <label className="grid min-w-0 gap-1.5">
            Đơn vị{" "}
            <select
              className={input}
              value={node.configuration.unit ?? "DAYS"}
              onChange={(event) =>
                update({
                  ...node,
                  configuration: {
                    ...node.configuration,
                    unit: event.target.value as typeof node.configuration.unit,
                  },
                })
              }
            >
              {waitUnits.map((unit) => (
                <option key={unit}>{unit}</option>
              ))}
            </select>
          </label>
        </div>
      );
    case "WAIT_UNTIL_TIME":
      return (
        <label className="grid min-w-0 gap-1.5">
          Thời điểm chờ (ISO có offset)
          <input
            className={input}

            placeholder="2027-01-15T09:00:00+07:00"
            value={node.configuration.untilAt ?? ""}
            onChange={(event) =>
              update({
                ...node,
                configuration: { untilAt: event.target.value || null },
              })
            }
          />
        </label>
      );
    case "CHECK_INTERACTION":
      return (
        <div className="grid gap-3 sm:grid-cols-2">
          <label className="grid min-w-0 gap-1.5">
            Sự kiện{" "}
            <select
              className={input}
              value={node.configuration.eventType ?? ""}
              onChange={(event) =>
                update({
                  ...node,
                  configuration: {
                    eventType: (event.target.value ||
                      null) as typeof node.configuration.eventType,
                    sendStatus: null,
                  },
                })
              }
            >
              <option value="">Chọn sự kiện</option>
              {interactionEventTypes.map((type) => (
                <option key={type}>{type}</option>
              ))}
            </select>
          </label>
          {node.configuration.eventType === "SEND_RESULT" && (
            <label className="grid min-w-0 gap-1.5">
              Kết quả gửi{" "}
              <select
                className={input}
                value={node.configuration.sendStatus ?? ""}
                onChange={(event) =>
                  update({
                    ...node,
                    configuration: {
                      ...node.configuration,
                      sendStatus: (event.target.value ||
                        null) as typeof node.configuration.sendStatus,
                    },
                  })
                }
              >
                <option value="">Chọn kết quả</option>
                {sendStatuses.map((status) => (
                  <option key={status}>{status}</option>
                ))}
              </select>
            </label>
          )}
        </div>
      );
    case "CHECK_CONDITION": {
      const paths = node.configuration.paths ?? [];
      return (
        <div className="grid gap-2">
          {paths.map((path, index) => (
            <div
              key={path.id}
              className="grid gap-3 rounded-control border border-line p-3"
            >
              <input
                className={input}
                aria-label="Tên nhánh"
                value={path.label}
                onChange={(event) =>
                  update({
                    ...node,
                    configuration: {
                      paths: paths.map((item) =>
                        item.id === path.id
                          ? { ...item, label: event.target.value }
                          : item,
                      ),
                    },
                  })
                }
              />
              <label className="grid min-w-0 gap-1.5">
                Khớp{" "}
                <select
                  className={input}
                  value={path.expression.mode}
                  onChange={(event) =>
                    update({
                      ...node,
                      configuration: {
                        paths: paths.map((item) =>
                          item.id === path.id
                            ? {
                                ...item,
                                expression: {
                                  ...item.expression,
                                  mode: event.target.value as "ALL" | "ANY",
                                },
                              }
                            : item,
                        ),
                      },
                    })
                  }
                >
                  <option value="ALL">Tất cả</option>
                  <option value="ANY">Bất kỳ</option>
                </select>
              </label>
              {(path.expression.conditions ?? []).map(
                (condition, conditionIndex) => {
                  const change = (next: Condition | null) =>
                    update({
                      ...node,
                      configuration: {
                        paths: paths.map((item) =>
                          item.id === path.id
                            ? {
                                ...item,
                                expression: {
                                  ...item.expression,
                                  conditions: next
                                    ? item.expression.conditions.map(
                                        (value, index) =>
                                          index === conditionIndex
                                            ? next
                                            : value,
                                      )
                                    : item.expression.conditions.filter(
                                        (_, index) => index !== conditionIndex,
                                      ),
                                },
                              }
                            : item,
                        ),
                      },
                    });
                  return (
                    <div
                      className="grid w-full gap-2 rounded-control bg-canvas p-2"
                      key={conditionIndex}
                    >
                      <div className="flex items-center gap-2">
                        <select
                          className={`${input} min-w-0`}
                          aria-label="Trường hồ sơ"
                          value={condition.fieldId}
                          onChange={(event) =>
                            change({
                              ...condition,
                              fieldId: Number(event.target.value),
                            })
                          }
                        >
                          <option value={0}>Chọn trường</option>
                          {fields.data?.map((field) => (
                            <option key={field.id} value={field.id}>
                              {field.label}
                            </option>
                          ))}
                        </select>
                        <button
                          className={`${squareButton} shrink-0 text-danger`}
                          aria-label="Xóa điều kiện"
                          title="Xóa điều kiện"
                          type="button"
                          onClick={() => change(null)}
                        >
                          <Trash2 size={16} aria-hidden="true" />
                        </button>
                      </div>
                      <select
                        className={input}
                        aria-label="Toán tử"
                        value={condition.operator}
                        onChange={(event) =>
                          change({
                            ...condition,
                            operator: event.target.value as Operator,
                            values: [],
                          })
                        }
                      >
                        {Object.entries(operators).map(([key, label]) => (
                          <option key={key} value={key}>
                            {label}
                          </option>
                        ))}
                      </select>
                      {!["EMPTY", "NOT_EMPTY"].includes(condition.operator) && (
                        <input
                          className={input}
                          aria-label="Giá trị điều kiện"
                          value={condition.values.join(",")}
                          onChange={(event) =>
                            change({
                              ...condition,
                              values:
                                condition.operator === "IN"
                                  ? event.target.value.split(",")
                                  : [event.target.value],
                            })
                          }
                        />
                      )}
                    </div>
                  );
                },
              )}
              <div className="flex justify-end gap-2">
                <button
                  className={squareButton}
                  aria-label="Thêm điều kiện"
                  title="Thêm điều kiện"
                  type="button"
                  onClick={() =>
                    update({
                      ...node,
                      configuration: {
                        paths: paths.map((item) =>
                          item.id === path.id
                            ? {
                                ...item,
                                expression: {
                                  ...item.expression,
                                  conditions: [
                                    ...item.expression.conditions,
                                    { fieldId: 0, operator: "EQ", values: [] },
                                  ],
                                },
                              }
                            : item,
                        ),
                      },
                    })
                  }
                >
                  <Plus size={16} aria-hidden="true" />
                </button>
                <button
                  className={squareButton}
                  type="button"
                  aria-label="Đưa nhánh lên"
                  title="Đưa nhánh lên"
                  disabled={index === 0}
                  onClick={() => {
                    const reordered = [...paths];
                    [reordered[index - 1], reordered[index]] = [
                      reordered[index],
                      reordered[index - 1],
                    ];
                    update({ ...node, configuration: { paths: reordered } });
                  }}
                >
                  <ArrowUp size={16} aria-hidden="true" />
                </button>
                <button
                  className={`${squareButton} text-danger`}
                  type="button"
                  aria-label="Xóa nhánh"
                  title="Xóa nhánh"
                  onClick={() => removePath(path.id)}
                >
                  <Trash2 size={16} aria-hidden="true" />
                </button>
              </div>
            </div>
          ))}
          <button
            className={`${secondary} justify-self-start`}
            type="button"
            aria-label="Thêm nhánh"
            title="Thêm nhánh"
            disabled={paths.length >= 10}
            onClick={() =>
              update({
                ...node,
                configuration: {
                  paths: [
                    ...paths,
                    {
                      id: crypto.randomUUID(),
                      label: "Nhánh mới",
                      expression: { mode: "ALL", conditions: [] },
                    },
                  ],
                },
              })
            }
          >
            <GitBranchPlus size={16} aria-hidden="true" /> Thêm nhánh
          </button>
        </div>
      );
    }
    case "EMAIL":
    case "ZNS":
      return (
        <div className="grid gap-3 sm:grid-cols-2">
          <label className="grid min-w-0 gap-1.5">
            Kết nối{" "}
            <select
              className={input}
              value={node.configuration.connectorId ?? ""}
              onChange={(event) =>
                update({
                  ...node,
                  configuration: {
                    connectorId: Number(event.target.value) || null,
                  },
                })
              }
            >
              <option value="">Chọn kết nối</option>
              {connections.data
                ?.filter((item) => item.channel === channel)
                .map((item) => (
                  <option key={item.id} value={item.id}>
                    {item.name}
                  </option>
                ))}
            </select>
          </label>
          <label className="grid min-w-0 gap-1.5">
            Mẫu{" "}
            <select
              className={input}
              value={node.configuration.templateId ?? ""}
              onChange={(event) => {
                const template = templates.data?.find(
                  (item) => item.id === Number(event.target.value),
                );
                update({
                  ...node,
                  configuration: {
                    ...node.configuration,
                    templateId: template?.id ?? null,
                    templateVersion: template?.version ?? null,
                  },
                });
              }}
            >
              <option value="">Chọn mẫu</option>
              {templates.data
                ?.filter(
                  (item) =>
                    item.content.connectorId === node.configuration.connectorId,
                )
                .map((item) => (
                  <option key={item.id} value={item.id}>
                    {item.content.name} (v{item.version})
                  </option>
                ))}
            </select>
          </label>
          {pinned.data && (
            <section className={`${panel} overflow-hidden sm:col-span-2`}>
              <header className="flex items-start justify-between gap-3 border-b border-line bg-surface-subtle px-3 py-2">
                <div className="min-w-0">
                  <h3 className="text-sm font-semibold">
                    Dữ liệu điền vào mẫu
                  </h3>
                  <p className="break-words text-xs text-muted">
                    {pinned.data.content.name}
                  </p>
                </div>
                <span className="shrink-0 rounded-full bg-primary-soft px-2 py-0.5 text-xs font-medium text-primary">
                  Phiên bản {pinned.data.version}
                </span>
              </header>
              {pinned.data.content.variables.length === 0 ? (
                <p className="px-3 py-2.5 text-sm text-muted">
                  Mẫu này không dùng biến.
                </p>
              ) : (
                <dl className="divide-y divide-line text-sm">
                  {pinned.data.content.variables.map((variable) => (
                    <div
                      key={variable.name}
                      className="grid grid-cols-[minmax(0,1fr)_auto_minmax(0,1fr)] items-center gap-3 px-3 py-2.5"
                    >
                      <dt className="min-w-0">
                        <code className="break-all rounded bg-neutral-soft px-1.5 py-0.5 text-xs text-neutral">
                          {variable.name}
                        </code>
                      </dt>
                      <ArrowRight
                        size={14}
                        aria-hidden="true"
                        className="text-muted"
                      />
                      <dd className="min-w-0">
                        <span className="block break-words font-medium">
                          {fields.data?.find(
                            ({ id }) => id === variable.fieldId,
                          )?.label ?? `#${variable.fieldId}`}
                        </span>
                        <span className="text-xs text-muted">
                          {fieldLabels[variable.type]}
                          {variable.required && " · Bắt buộc"}
                        </span>
                      </dd>
                    </div>
                  ))}
                </dl>
              )}
            </section>
          )}
          {pinned.error && (
            <p role="alert">Không đọc được phiên bản mẫu đã chọn.</p>
          )}
        </div>
      );
    default:
      return null;
  }
}
