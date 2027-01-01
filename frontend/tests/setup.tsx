import "@testing-library/jest-dom/vitest";
import { cleanup } from "@testing-library/react";
import { afterEach, beforeEach, vi } from "vitest";
import { navigation, router } from "./helpers";

vi.mock("next/navigation", () => ({
  useRouter: () => router,
  usePathname: () => navigation.pathname,
  useParams: () => navigation.params,
  useSearchParams: () => new URLSearchParams(navigation.search),
}));

beforeEach(() => {
  localStorage.clear();
  Object.assign(navigation, { pathname: "/dashboard", params: {}, search: "" });
});

afterEach(() => {
  cleanup();
  vi.clearAllMocks();
  vi.unstubAllGlobals();
});
