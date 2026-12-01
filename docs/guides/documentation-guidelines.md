# Documentation guidelines — banking-mvp

Documentation is a first-class deliverable of banking-mvp, not an afterthought. It is written **incrementally**, in the same PR as the change it describes, and is part of the Definition of Done.

This guide is written in **English**, consistent with the `README.md` and all project documents.

---

## 1. Documentation layout in the repository

```text
docs/
├── adr/               Architecture Decision Records (one file per decision)
├── guides/            Contributor workflow guides (commits, PRs, docs, tests, code)
├── overview/          General description and detailed technical description
└── templates/         Templates, including adr-template.md
.github/
└── PULL_REQUEST_TEMPLATE.md   Pull request template
AGENTS.md              Instructions for AI coding agents (root)
CLAUDE.md              Instructions specific to Claude Code (root)
GLOSSARY.md            Shared vocabulary (root)
README.md              Entry point: overview, flows, data model, API, operation, ADRs
```

The **ADR template** lives at **`docs/templates/adr-template.md`**. Copy it to `docs/adr/` when starting a new ADR.

---

## 2. Document types and where they belong

| Type                    | Location              | Language | Mutability                                         |
| ----------------------- | --------------------- | -------- | -------------------------------------------------- |
| ADR                     | `docs/adr/`           | en       | Immutable once accepted (see section 4)            |
| General description     | `docs/overview/`      | en       | Living document                                    |
| Technical description   | `docs/overview/`      | en       | Living document                                    |
| Guides                  | `docs/guides/`        | en       | Living                                             |
| ADR template            | `docs/templates/`     | en       | Living                                             |
| PR template             | `.github/`            | en       | Living                                             |
| Code documentation      | Java comments         | en       | Updated with the code                              |
| `AGENTS.md` / `CLAUDE.md` | root                | en       | Updated with the repository                        |
| `GLOSSARY.md`           | root                  | en       | Updated when new domain/technical terms arise      |
| `README.md`             | root                  | en       | Entry point; updated when flow/API/data model changes |

If a document about the same topic exists elsewhere, keep them consistent. For architecture decisions, the **specific ADR wins** over the general description, which wins over the README.

---

## 3. When to write or update documentation

Write or update documentation when:

- A new feature affects flow, API, data model, or user-observable behavior (`README.md`).
- An architecture decision is hard to reverse, has real alternatives, constrains other modules, or changes a correctness assumption (`docs/adr/`).
- A change leaves `AGENTS.md`, `CLAUDE.md`, a guide, or the glossary outdated (same PR).
- A bug is found (consider an entry in `docs/bugs/` if applicable, or update the relevant ADR/runbook).

Do not write a document for routine implementation choices, naming, or anything fully visible and easily reversible in code.

---

## 4. Architecture Decision Records (ADRs)

### 4.1 When to write an ADR

Write an ADR when the decision:

- is hard or expensive to reverse (database, schema, integration protocol, security model);
- has real alternatives that were considered and rejected;
- constrains other modules (e.g. idempotency and outbox rules);
- changes a correctness assumption (isolation, read path, lock ordering);
- would make a future reader ask "why on earth did they do it this way?".

Also write ADRs for **what you chose not to do** (e.g. not using a message broker) when it is a deliberate trade-off.

Do not write an ADR for routine implementation choices.

### 4.2 Structure (follow `docs/templates/adr-template.md`)

1. **Context:** the forces at play, the problem, constraints, and why the decision is needed now.
2. **Decision:** what we do, in active voice and precise enough to be checked against the code (numbers, formats, rules).
3. **Alternatives considered:** each real alternative, with the reason it was rejected. Alternatives must be genuinely plausible, not strawmen.
4. **Consequences:** split into **Positive** and **Negative**. The negatives must be honest; an ADR with no downsides is not credible.
5. **References:** papers, reference implementations, and links to other ADRs.

### 4.3 Naming and numbering

- File: `docs/adr/NNNN-<kebab-slug>.md`, with a sequential number (`0001`, `0002`, …).
- Document title: `# NNNN <Title>`; cross-references in text use the same number (`ADR-003`).
- Numbers are never reused, even for rejected or superseded ADRs.

### 4.4 Lifecycle and status

States: **Proposed** → **Accepted** → (**Obsolete** | **Superseded**). Rejected proposals are kept, marked as such, with the reasoning.

- An accepted ADR is **not rewritten**. Typos and broken links may be fixed. To change a decision, write a **new ADR** that supersedes the old one, and mark the old one as superseded.

---

## 5. Synchronization with implementation

- When code and documentation diverge, the divergence is a bug in one of them. Fix it in the same PR and say which side was wrong.
- If a change leaves `AGENTS.md`, `CLAUDE.md`, a guide, or the glossary outdated, update it in the same PR.
- Do not duplicate information unnecessarily. Each document has a clear purpose and refers to other documents when more detail is available elsewhere.

---

## 6. Style and formatting conventions

- **Language:** English in all documents, code, comments, JavaDocs, commit messages, and ADRs. No Portuguese, no mixed languages.
- **Title:** use `# ` for the document title.
- **Heading hierarchy:** `#` (H1) only for the document title; use `##` for main sections, `###` for subsections, and so on, without skipping levels.
- **Code blocks:** always with a language identifier (e.g. `` ```java ``, `` ```bash ``, `` ```yaml ``, `` ```mermaid ``).
- **Links:** use relative Markdown links (`[commit-guidelines.md](./commit-guidelines.md)`). Verify links resolve.
- **Tables:** consistent alignment and descriptive headers.
- **Terminology:** use the [`GLOSSARY.md`](../../GLOSSARY.md). Introduce new terms only when necessary and register them in the glossary.
- **File names:** lowercase, kebab-case, `.md` extension.

---

## 7. Diagrams

- Use **Mermaid** blocks or ASCII diagrams so they live in version control and render on GitHub. Avoid binary image formats unless unavoidable.
- A diagram supports the text; it does not replace the explanation of invariants.

---

## 8. Code-level documentation

- **Comments explain why**, not what. Link to the ADR or relevant section for non-obvious decisions.
- Persisted formats (database schema, `idempotency_keys`, `outbox_events` tables) are documented in the `README.md` (data model) and near the relevant code.
- Do not duplicate method signatures in comments; explain contract, error behavior, and concurrency requirements when not obvious.

---

## 9. Review and quality checks

A documentation change is reviewed like code. Check:

- Is it accurate against the current code and ADRs?
- Are the alternatives real and the negatives honest?
- Do relative links resolve? Do referenced file and directory names exist?
- Are claims backed by evidence, or clearly marked as hypotheses?
- Is the language English?
- Is there no unnecessary duplication with other documents?

---

## 10. For AI agents

When documenting, agents follow the templates exactly, use valid relative links, never rewrite an accepted ADR (propose one that supersedes it), report contradictions between documents instead of silently choosing one side, and never report measured results they did not obtain from a real execution.
