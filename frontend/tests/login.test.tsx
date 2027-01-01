import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { expect, test } from "vitest";
import LoginPage from "@/app/(auth)/login/page";
import { AuthProvider } from "@/context/AuthContext";
import { apiError, fakeBackend, router, SESSION, type Routes } from "./helpers";

async function signIn(routes: Routes) {
  const calls = fakeBackend(routes);
  render(<AuthProvider><LoginPage /></AuthProvider>);
  await userEvent.type(screen.getByLabelText("Adresse e-mail"), "test@example.test");
  await userEvent.type(screen.getByLabelText("Mot de passe"), "Password1");
  await userEvent.click(screen.getByRole("button", { name: "Se connecter" }));
  return calls;
}

test.each([[50, "/dashboard"], [0, "/onboarding"]])("login with a profile at %i %% opens %s", async (completionPercent, page) => {
  const calls = await signIn({
    ...SESSION,
    "GET /api/profile": { body: { completionPercent } },
    "POST /api/auth/login": { body: { token: "new-token" } },
  });

  await waitFor(() => expect(router.push).toHaveBeenCalledWith(page));
  expect(calls[0].body).toEqual({ email: "test@example.test", password: "Password1" });
  expect(localStorage.getItem("medicare.token")).toBe("new-token");
  expect(calls.find((call) => call.route === "GET /api/account")?.token).toBe("Bearer new-token");
});

test.each([
  [401, "unauthorized", "E-mail ou mot de passe incorrect."],
  [403, "account_disabled", "Ce compte est désactivé. Contactez un administrateur."],
  [429, "too_many_logins", "Trop de tentatives. Réessayez dans quelques minutes."],
  [500, "internal_error", "Connexion impossible pour le moment. Réessayez plus tard."],
])("login error %i is explained", async (status, code, message) => {
  await signIn({ "POST /api/auth/login": apiError(status, code) });

  expect(await screen.findByRole("alert")).toHaveTextContent(message);
  expect(router.push).not.toHaveBeenCalled();
  expect(localStorage.getItem("medicare.token")).toBeNull();
  expect(screen.getByRole("button", { name: "Se connecter" })).toBeEnabled();
});

test("the form cannot be sent empty", () => {
  fakeBackend({});
  render(<AuthProvider><LoginPage /></AuthProvider>);
  expect(screen.getByRole("button", { name: "Se connecter" })).toBeDisabled();
});
