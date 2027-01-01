"use client";

import { RequireSession } from "@/components/layout/RequireSession";
import { Assistant } from "@/components/assistant/Assistant";
import { PageHeader } from "@/components/ui/states";

export default function AssistantPage() {
  return (
    <RequireSession>
      <PageHeader title="Assistant" subtitle="Posez une question sur le diabète. Les réponses viennent du guide thérapeutique." />
      <Assistant />
    </RequireSession>
  );
}
