import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { expect, test, vi } from "vitest";
import ProfilePage from "@/app/(app)/profile/page";
import { ThemeProvider } from "@/context/ThemeContext";
import { apiError, renderSignedIn, type Routes } from "./helpers";

async function changePassword(reply: Routes[string]) {
  // jsdom has no matchMedia, which the theme choice of this page needs
  vi.stubGlobal("matchMedia", () => ({ matches: false, addEventListener: () => {}, removeEventListener: () => {} }));
  const calls = renderSignedIn(<ThemeProvider><ProfilePage /></ThemeProvider>, { "PUT /api/account/password": reply });
  await userEvent.type(await screen.findByLabelText("Mot de passe actuel"), "Password1");
  await userEvent.type(screen.getByLabelText("Nouveau mot de passe"), "Password2");
  await userEvent.type(screen.getByLabelText("Confirmer"), "Password2");
  await userEvent.click(screen.getByRole("button", { name: "Changer le mot de passe" }));
  return calls;
}

test("after a password change this device continues with the new token", async () => {
  const calls = await changePassword({ body: { token: "renewed-token" } });

  expect(await screen.findByText("Mot de passe modifié. Vos autres appareils sont déconnectés.")).toBeInTheDocument();
  expect(calls.at(-1)).toMatchObject({ body: { currentPassword: "Password1", newPassword: "Password2" }, token: "Bearer test-token" });
  expect(localStorage.getItem("medicare.token")).toBe("renewed-token");
});

test("a wrong current password keeps the session", async () => {
  await changePassword(apiError(422, "validation_error", [{ field: "currentPassword", rule: "mismatch", message: "" }]));

  await waitFor(() => expect(screen.getByText("Le mot de passe actuel est incorrect.")).toBeInTheDocument());
  expect(localStorage.getItem("medicare.token")).toBe("test-token");
});
