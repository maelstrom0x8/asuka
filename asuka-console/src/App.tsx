import { lazy, Suspense } from "react";
import { Navigate, Route, Routes } from "react-router-dom";

const DesignExploration = lazy(
  () => import("./components/brand/DesignExploration"),
);
const MotionExploration = lazy(
  () => import("./components/brand/MotionExploration"),
);
const ThreeExploration = lazy(
  () => import("./components/brand/ThreeExploration"),
);
const GraphExploration = lazy(
  () => import("./components/brand/GraphExploration"),
);

export default function App() {
  return (
    <Suspense fallback={<div />}>
      <Routes>
        <Route path="/" element={<DesignExploration />} />
        <Route path="/motions" element={<MotionExploration />} />
        <Route path="/3ds" element={<ThreeExploration />} />
        <Route path="/graphs" element={<GraphExploration />} />
        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
    </Suspense>
  );
}
