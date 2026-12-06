import { useState, type ChangeEvent, type FormEvent } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { motion } from 'motion/react';
import { ArrowLeft, CheckCircle2, FileJson, Upload } from 'lucide-react';
import { useImportPhaser } from '../api/queries';

const MAX_BYTES = 10 * 1024 * 1024;

export default function ImportsPage() {
  const navigate = useNavigate();
  const importMutation = useImportPhaser();
  const [rawJson, setRawJson] = useState<string>('');
  const [localError, setLocalError] = useState<string | null>(null);
  const [fileName, setFileName] = useState<string | null>(null);

  const handleFile = async (e: ChangeEvent<HTMLInputElement>) => {
    setLocalError(null);
    const file = e.target.files?.[0];
    if (!file) return;
    if (file.size > MAX_BYTES) {
      setLocalError(`File exceeds maximum allowed size (${(MAX_BYTES / (1024 * 1024)).toFixed(0)} MiB).`);
      return;
    }
    const text = await file.text();
    setFileName(file.name);
    setRawJson(text);
  };

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault();
    setLocalError(null);
    if (!rawJson.trim()) {
      setLocalError('Select a site package file or paste JSON before importing.');
      return;
    }
    try {
      const parsed: unknown = JSON.parse(rawJson);
      if (typeof parsed !== 'object' || parsed === null) {
        setLocalError('Import payload must be a JSON object.');
        return;
      }
    } catch {
      setLocalError('Payload is not valid JSON.');
      return;
    }
    importMutation.mutate(rawJson, {
      onSuccess: (result) => {
        navigate(`/excavations/${encodeURIComponent(result.run.excavationId)}`);
      },
    });
  };

  return (
    <div className="ak-page">
      <header className="ak-ws-header">
        <div className="ak-brand">
          <Link to="/excavations" className="ak-brand-link">
            <img src="/favicon.svg" alt="Asuka" className="ak-brand-mark" />
            <span className="ak-wordmark">ASUKA</span>
          </Link>
          <span className="ak-header-divider" />
          <span className="ak-header-context">Import Site</span>
        </div>
        <Link to="/excavations" className="ak-btn">
          <ArrowLeft size={13} />
          Back to Excavations
        </Link>
      </header>

      <main className="ak-narrow-main">
        <motion.form
          className="ak-card"
          onSubmit={handleSubmit}
          initial={{ opacity: 0, y: 10 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ duration: 0.2 }}
        >
          <div className="ak-panel-head">
            <h1 className="ak-section-title">Import Excavation Package</h1>
            {fileName && <span className="mono ak-muted-sm">{fileName}</span>}
          </div>

          <p className="ak-muted">
            Upload a structured excavation file containing contexts, field notes, finds, dated samples, and
            interpretations. All records are validated before saving.
          </p>

          <label className="ak-dropzone">
            <FileJson size={22} color="#ddf13e" />
            <span>Choose a site JSON file</span>
            <input type="file" accept=".json,application/json" onChange={handleFile} hidden />
          </label>

          <textarea
            className="ak-textarea mono"
            rows={12}
            placeholder='{ "excavation": { "id": "site-1", "name": "..." }, "contexts": [...] }'
            value={rawJson}
            onChange={(e) => setRawJson(e.target.value)}
          />

          {(localError || importMutation.error) && (
            <div className="ak-alert ak-alert-conflict">
              {localError ?? importMutation.error?.message}
            </div>
          )}

          {importMutation.isSuccess && (
            <div className="ak-alert ak-alert-consistent">
              <CheckCircle2 size={14} /> Imported successfully. Opening workbench...
            </div>
          )}

          <div className="ak-toolbar-group">
            <button
              type="submit"
              className="ak-btn ak-btn-signal"
              disabled={importMutation.isPending}
            >
              <Upload size={13} />
              {importMutation.isPending ? 'Importing...' : 'Import Site'}
            </button>
          </div>
        </motion.form>
      </main>
    </div>
  );
}

