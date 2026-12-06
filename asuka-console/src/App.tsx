import { lazy, Suspense } from "react";
import { Navigate, Route, Routes } from "react-router-dom";
import LandingPage from "./pages/LandingPage";
import {
  ChangelogPage,
  FieldGuidePage,
  MethodologyPage,
} from "./pages/PublicInfoPages";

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
        <Route path="/" element={<LandingPage />} />
        <Route path="/methodology" element={<MethodologyPage />} />
        <Route path="/guide" element={<FieldGuidePage />} />
        <Route path="/changelog" element={<ChangelogPage />} />
        <Route path="/brand" element={<DesignExploration />} />
        <Route path="/brand/motions" element={<MotionExploration />} />
        <Route path="/brand/3ds" element={<ThreeExploration />} />
        <Route path="/brand/graphs" element={<GraphExploration />} />
        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
    </Suspense>
  );
}
