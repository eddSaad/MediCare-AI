"use client";

import { Info } from "lucide-react";
import { useState, type FormEvent } from "react";
import { Field } from "@/components/ui/fields";
import { ErrorBanner, Skeleton } from "@/components/ui/states";
import { ApiError, chatApi } from "@/lib/api";
import type { ChatAnswer } from "@/lib/types";

const MIN = 3;
const MAX = 500;

const EXAMPLES = [
  "Quelle activité physique est conseillée quand on a un diabète ?",
  "Comment reconnaître une hypoglycémie ?",
  "كيف أعتني بقدميّ إذا كنت مصابا بالسكري؟",
];

/** Direction from the main script, so an Arabic text that starts with a drug name stays right to left. */
function textDirection(text: string) {
  const arabic = text.match(/\p{Script=Arabic}/gu)?.length ?? 0;
  const latin = text.match(/\p{Script=Latin}/gu)?.length ?? 0;
  return arabic > latin ? { dir: "rtl", lang: "ar" } : { dir: "ltr" };
}

function chatError(error: unknown) {
  if (error instanceof ApiError) {
    if (error.status === 422) return `Écrivez une question de ${MIN} à ${MAX} caractères.`;
    if (error.status === 429) return "Vous avez posé beaucoup de questions. Réessayez dans quelques minutes.";
    if (error.status === 503) return "L’assistant est indisponible. Réessayez plus tard.";
    if (error.status === 504) return "L’assistant a mis trop de temps à répondre. Réessayez.";
    if (error.status === 0) return "Impossible de joindre le serveur. Vérifiez votre connexion.";
  }
  return "Impossible d’obtenir une réponse.";
}

export function Assistant() {
  const [question, setQuestion] = useState("");
  const [asked, setAsked] = useState("");
  const [answer, setAnswer] = useState<ChatAnswer | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  const text = question.trim();

  async function ask(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (busy || text.length < MIN) return;
    setBusy(true);
    setError("");
    setAnswer(null);
    setAsked(text);
    try {
      setAnswer(await chatApi.ask(text));
    } catch (failure) {
      setError(chatError(failure));
    } finally {
      setBusy(false);
    }
  }

  return (
    <>
      <div className="banner">
        <Info size={20} aria-hidden="true" />
        <span>
          Votre question est envoyée à un service d’IA externe : n’écrivez pas votre nom ni d’information personnelle.{" "}
          <strong>Ceci n’est pas un avis médical.</strong>
        </span>
      </div>

      <form className="card card-pad col gap-16" onSubmit={ask} aria-busy={busy}>
        <Field id="question" label="Votre question" hint={`En français, en arabe ou en anglais. ${text.length}/${MAX} caractères.`}>
          <textarea id="question" className="input" value={question} maxLength={MAX} disabled={busy} {...textDirection(question)}
            onChange={(event) => setQuestion(event.target.value)} />
        </Field>
        <div className="col gap-8">
          <span className="t-sm muted">Exemples</span>
          <div className="choices">
            {EXAMPLES.map((example) => (
              <button key={example} type="button" className="choice" disabled={busy} {...textDirection(example)}
                onClick={() => setQuestion(example)}>
                {example}
              </button>
            ))}
          </div>
        </div>
        <button className="btn btn-primary" style={{ alignSelf: "flex-start" }} type="submit" disabled={busy || text.length < MIN}>
          {busy ? "Recherche en cours…" : "Demander"}
        </button>
      </form>

      {busy && <Skeleton height={180} />}
      {error && <ErrorBanner message={error} />}
      {answer && (
        <section className="card card-pad col gap-16" aria-label="Réponse de l’assistant" aria-live="polite">
          <h2 className="t-h3" {...textDirection(asked)}>{asked}</h2>
          <p style={{ whiteSpace: "pre-line" }} {...textDirection(answer.answer)}>{answer.answer}</p>
          <hr className="divider" />
          {answer.sources.length ? (
            <div className="col gap-8">
              <span className="t-sm strong">Pages du guide utilisées</span>
              <div className="row-wrap">
                {answer.sources.map(({ document, page }) => (
                  <span key={`${document}:${page}`} className="badge badge-neutral" title={document}>Page {page}</span>
                ))}
              </div>
            </div>
          ) : (
            <p className="t-sm muted">Aucune page du guide n’a été utilisée pour cette réponse.</p>
          )}
        </section>
      )}
    </>
  );
}
