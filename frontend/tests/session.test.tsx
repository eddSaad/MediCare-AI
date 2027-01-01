import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { expect, test } from "vitest";
import { AppShell } from "@/components/layout/AppShell";
import { RequireSession } from "@/components/layout/RequireSession";
import { AuthProvider } from "@/context/AuthContext";
import { apiError, fakeBackend, renderSignedIn, router } from "./helpers";

const page = <AppShell><RequireSession><p>Contenu privé</p></RequireSession></AppShell>;

test("a visitor is sent to the login page and sees nothing private", async () => {
  const calls = fakeBackend({});
  render(<AuthProvider>{page}</AuthProvider>);

  await waitFor(() => expect(router.replace).toHaveBeenCalledWith("/login"));
  expect(screen.queryByText("Contenu privé")).not.toBeInTheDocument();
  expect(calls).toEqual([]);
});

test("an expired session is cleared and sent to the login page", async () => {
  renderSignedIn(page, { "GET /api/account": apiError(401, "unauthorized"), "GET /api/profile": apiError(401, "unauthorized") });

  await waitFor(() => expect(router.replace).toHaveBeenCalledWith("/login"));
  expect(localStorage.getItem("medicare.token")).toBeNull();
});

test("a signed-in user sees the page, then logs out", async () => {
  renderSignedIn(page);

  expect(await screen.findByText("Contenu privé")).toBeInTheDocument();
  expect(router.replace).not.toHaveBeenCalled();
  expect(screen.queryByText("Administration")).not.toBeInTheDocument();

  await userEvent.click(screen.getByRole("button", { name: "Se déconnecter" }));
  await waitFor(() => expect(router.replace).toHaveBeenCalledWith("/login"));
  expect(localStorage.getItem("medicare.token")).toBeNull();
  expect(screen.queryByText("Contenu privé")).not.toBeInTheDocument();
});
