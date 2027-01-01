import { screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { expect, test } from "vitest";
import AssistantPage from "@/app/(app)/assistant/page";
import { apiError, renderSignedIn, type Routes } from "./helpers";

async function ask(question: string, reply: Routes[string]) {
  const calls = renderSignedIn(<AssistantPage />, { "POST /api/chat": reply });
  await userEvent.type(await screen.findByLabelText("Votre question"), question);
  await userEvent.click(screen.getByRole("button", { name: "Demander" }));
  return calls;
}

const answer = () => screen.findByRole("region", { name: "Réponse de l’assistant" });

test("an answer shows the question and the pages used", async () => {
  const calls = await ask("  Quelle activité ?  ", { body: { answer: "Marchez chaque jour.", sources: [{ document: "guide.pdf", page: 30 }, { document: "guide.pdf", page: 32 }] } });

  const region = await answer();
  expect(region).toHaveTextContent("Quelle activité ?");
  expect(region).toHaveTextContent("Page 30");
  expect(region).toHaveTextContent("Page 32");
  expect(screen.getByText("Marchez chaque jour.")).toHaveAttribute("dir", "ltr");
  expect(calls.at(-1)?.body).toEqual({ question: "Quelle activité ?" });
});

test("an answer outside the guide says that no page was used", async () => {
  await ask("Quel est le prix ?", { body: { answer: "Le guide n’en parle pas.", sources: [] } });

  expect(await answer()).toHaveTextContent("Aucune page du guide n’a été utilisée");
});

test("Arabic is shown right to left, even after a Latin drug name", async () => {
  await ask("ما هو الأنسولين؟", { body: { answer: "Metformine دواء لعلاج مرض السكري من النوع الثاني", sources: [] } });

  await answer();
  expect(screen.getByRole("heading", { name: "ما هو الأنسولين؟" })).toHaveAttribute("dir", "rtl");
  const text = screen.getByText(/Metformine/);
  expect(text).toHaveAttribute("dir", "rtl");
  expect(text).toHaveAttribute("lang", "ar");
  expect(screen.getByLabelText("Votre question")).toHaveAttribute("dir", "rtl");
});

test.each([
  [429, "too_many_questions", "Vous avez posé beaucoup de questions."],
  [503, "chat_unavailable", "L’assistant est indisponible."],
  [504, "chat_timeout", "L’assistant a mis trop de temps à répondre."],
])("error %i is explained", async (status, code, message) => {
  await ask("Bonjour", apiError(status, code));

  expect(await screen.findByRole("alert")).toHaveTextContent(message);
  expect(screen.queryByText("technical message")).not.toBeInTheDocument();
  expect(screen.getByRole("button", { name: "Demander" })).toBeEnabled();
});

test("the notice is visible and a short question cannot be sent", async () => {
  renderSignedIn(<AssistantPage />);

  expect(await screen.findByText("Ceci n’est pas un avis médical.")).toBeInTheDocument();
  await userEvent.type(screen.getByLabelText("Votre question"), "ab");
  expect(screen.getByRole("button", { name: "Demander" })).toBeDisabled();
});
