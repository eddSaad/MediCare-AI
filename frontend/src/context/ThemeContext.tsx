"use client";

import { createContext, useContext, useState } from "react";

export type ThemeChoice = "light" | "dark" | "system";

const STORAGE_KEY = "medicare.theme";
const ThemeContext = createContext<{ theme: ThemeChoice; setTheme: (theme: ThemeChoice) => void } | null>(null);

/** Runs before React to avoid a flash of the wrong theme (inlined in the root layout). */
export const themeInitScript = `(function(){try{var t=localStorage.getItem("${STORAGE_KEY}")||"system";
var d=t==="dark"||(t==="system"&&matchMedia("(prefers-color-scheme: dark)").matches);
if(d)document.documentElement.classList.add("dark")}catch(e){}})()`;

function applyTheme(theme: ThemeChoice) {
  const dark = theme === "dark" || (theme === "system" && matchMedia("(prefers-color-scheme: dark)").matches);
  document.documentElement.classList.toggle("dark", dark);
}

export function ThemeProvider({ children }: { children: React.ReactNode }) {
  // The saved choice is only needed by the theme switcher, rendered on the client
  const [theme, setThemeState] = useState<ThemeChoice>(() =>
    typeof window === "undefined" ? "system" : ((localStorage.getItem(STORAGE_KEY) as ThemeChoice) ?? "system"),
  );

  const setTheme = (next: ThemeChoice) => {
    localStorage.setItem(STORAGE_KEY, next);
    setThemeState(next);
    applyTheme(next);
  };

  return <ThemeContext.Provider value={{ theme, setTheme }}>{children}</ThemeContext.Provider>;
}

export function useTheme() {
  const context = useContext(ThemeContext);
  if (!context) throw new Error("useTheme must be used inside ThemeProvider");
  return context;
}
