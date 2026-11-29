import { useEffect, useLayoutEffect, useRef, useState } from "react";

// loader: () => Promise<data>. Reloads when any of `deps` change, or when reload() is called.
// deps must be simple values (strings, numbers, booleans): they become the request key.
export const useLoad = (loader, deps, onError) => {
  const [tick, setTick] = useState(0);
  const requestKey = JSON.stringify([...deps, tick]);

  // the last result, and which request it belongs to
  const [result, setResult] = useState({
    key: null,
    data: null,
    failed: false,
  });

  // always call the latest loader / onError without re-running the effect
  const loaderRef = useRef(loader);
  const onErrorRef = useRef(onError);
  useLayoutEffect(() => {
    loaderRef.current = loader;
    onErrorRef.current = onError;
  });

  useEffect(() => {
    let ignore = false; // a newer request (or unmount) wins

    loaderRef
      .current()
      .then((data) => {
        if (!ignore) setResult({ key: requestKey, data, failed: false });
      })
      .catch((err) => {
        if (ignore) return;
        setResult({ key: requestKey, data: null, failed: true });
        onErrorRef.current?.(err);
      });

    return () => {
      ignore = true;
    };
  }, [requestKey]);

  const loading = result.key !== requestKey;

  return {
    data: result.data, // the previous result stays visible while a new one loads
    loading,
    failed: !loading && result.failed,
    reload: () => setTick((t) => t + 1),
  };
};
