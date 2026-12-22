"use client";

import { useEffect, useRef, useState, type ReactNode } from "react";
import { usePathname, useParams } from "next/navigation";
import { Bot } from "lucide-react";
import { AdminSidebar } from "./AdminSidebar";
import { AdminHeader } from "./AdminHeader";
import { AgentPanel, agentOpenEvent } from "@/components/agent/AgentPanel";
import { secondary } from "@/components/ui/styles";

export function AdminShell({ children }: { children: ReactNode }) {
  const [collapsed, setCollapsed] = useState(false);
  const [agentOpen, setAgentOpen] = useState(false);
  const [conversation, setConversation] = useState("");
  const agentButton = useRef<HTMLButtonElement>(null);

  function selectConversation(id: string) {
    setConversation(id);
    localStorage.setItem("cjo.agent.conversation", id);
  }

  function closeAgent() {
    setAgentOpen(false);
    sessionStorage.removeItem("cjo.agent.open");
    agentButton.current?.focus();
  }

  useEffect(() => {
    if (sessionStorage.getItem("cjo.agent.open")) {
      setConversation(localStorage.getItem("cjo.agent.conversation") ?? "");
      setAgentOpen(true);
    }
    function openConversation(event: Event) {
      const id = (event as CustomEvent<string>).detail;
      selectConversation(id);
      sessionStorage.setItem("cjo.agent.open", "1");
      setAgentOpen(true);
    }
    window.addEventListener(agentOpenEvent, openConversation);
    return () => window.removeEventListener(agentOpenEvent, openConversation);
  }, []);

  const pathname = usePathname();
  const { id } = useParams<{ id?: string }>();
  const journeyId =
    /^\/journeys\/[^/]+/.test(pathname) && id !== "new" ? id : undefined;
  // Các trang sơ đồ dùng trọn vùng nội dung, không cuộn theo trang.
  const fullBleed =
    /^\/agent\/proposals\/[^/]+/.test(pathname) ||
    (Boolean(journeyId) && !/^\/journeys\/[^/]+\/runs/.test(pathname));
  return (
    <div
      className={fullBleed ? "flex h-dvh overflow-hidden" : "flex min-h-dvh"}
    >
      <a
        href="#main"
        className="sr-only focus:not-sr-only focus:fixed focus:left-3 focus:top-3 focus:z-50 focus:bg-white focus:px-3 focus:py-2"
      >
        Đến nội dung
      </a>
      <AdminSidebar
        collapsed={collapsed}
        onToggle={() => setCollapsed((value) => !value)}
      />
      <div className="flex min-w-0 flex-1 flex-col">
        <AdminHeader
          journeyId={journeyId}
          action={
            <button
              type="button"
              ref={agentButton}
              className={secondary}
              aria-expanded={agentOpen}
              aria-controls="agent-panel"
              aria-label="Trợ lý CJO"
              onClick={() => {
                if (agentOpen) closeAgent();
                else {
                  setConversation(
                    localStorage.getItem("cjo.agent.conversation") ?? "",
                  );
                  sessionStorage.setItem("cjo.agent.open", "1");
                  setAgentOpen(true);
                }
              }}
            >
              <Bot size={17} aria-hidden="true" />
              <span className="hidden sm:inline">Trợ lý CJO</span>
            </button>
          }
        />
        <main
          id="main"
          tabIndex={-1}
          className={
            fullBleed
              ? "flex min-h-0 flex-1 flex-col overflow-auto"
              : "flex-1 p-4 lg:p-6"
          }
        >
          {children}
        </main>
      </div>
      {agentOpen && (
        <AgentPanel
          conversationId={conversation}
          select={selectConversation}
          close={closeAgent}
          journeyId={journeyId}
          proposalId={
            pathname.match(/^\/agent\/proposals\/([0-9a-f-]{36})/)?.[1]
          }
        />
      )}
    </div>
  );
}
