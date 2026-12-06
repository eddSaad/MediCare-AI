"use client";

import { useCallback, useEffect, useState } from "react";

interface LoadState<T> {
  data: T | null;
  error: unknown;
  loading: boolean;
}

/** Runs an async loader on mount; `reload()` runs it again. */
export function useLoad<T>(loader: () => Promise<T>) {
  const [state, setState] = useState<LoadState<T>>({ data: null, error: null, loading: true });
  const [version, setVersion] = useState(0);

  useEffect(() => {
    let active = true; // ignore answers that arrive after unmount
    loader().then(
      (data) => active && setState({ data, error: null, loading: false }),
      (error) => active && setState((s) => ({ ...s, error, loading: false })),
    );
    return () => {
      active = false;
    };
    // The loader is an inline function: it runs on mount and on reload only
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [version]);

  const reload = useCallback(() => {
    setState((s) => ({ ...s, loading: true }));
    setVersion((v) => v + 1);
  }, []);

  return { ...state, reload };
}
