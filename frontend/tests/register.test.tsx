import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { expect, test } from "vitest";
import ForgotPasswordPage from "@/app/(auth)/forgot-password/page";
import RegisterPage from "@/app/(auth)/register/page";
import { AuthProvider } from "@/context/AuthContext";
import { fakeBackend, router, SESSION } from "./helpers";

async function register(password: string) {
  const calls = fakeBackend({ ...SESSION, "POST /api/auth/register": { status: 201, body: { token: "new-token" } } });
  render(<AuthProvider><RegisterPage /></AuthProvider>);
  await userEvent.type(screen.getByLabelText("Adresse e-mail"), "test@example.test");
  await userEvent.type(screen.getByLabelText("Mot de passe"), password);
  await userEvent.type(screen.getByLabelText("Confirmer le mot de passe"), password);
  await userEvent.click(screen.getByRole("checkbox"));
  await userEvent.click(screen.getByRole("button", { name: "Créer mon compte" }));
  return calls;
}

test.each([
  ["73 letters", "1" + "a".repeat(72)],
  ["37 characters that take 73 bytes", "1" + "é".repeat(36)],
])("a password of %s is refused before it is sent", async (_, password) => {
  const calls = await register(password);

  expect(screen.getByText(/Mot de passe trop long : 72 caractères maximum/)).toBeInTheDocument();
  expect(calls).toEqual([]);
});

test("a password of exactly 72 bytes is accepted", async () => {
  await register("12" + "é".repeat(35));
  await waitFor(() => expect(router.push).toHaveBeenCalledWith("/onboarding"));
});

test("the forgot password page does not promise an email", () => {
  render(<ForgotPasswordPage />);

  expect(screen.getByText(/n’est pas encore disponible. Aucun e-mail ne vous sera envoyé/)).toBeInTheDocument();
  expect(screen.queryByRole("textbox")).not.toBeInTheDocument();
  expect(screen.queryByText(/vient d’être envoyé/)).not.toBeInTheDocument();
});
