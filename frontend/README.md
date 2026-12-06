# MediCare AI — Frontend

Next.js 16 (App Router, TypeScript), French UI, built from the Claude Design canvas.

## Run

```bash
npm install
cp .env.example .env.local   # NEXT_PUBLIC_API_URL, default http://localhost:8080
npm run dev                  # http://localhost:3000
npm run lint && npm run build
```

The backend must be running (see `../backend`).

## Structure

```
src/
├── app/
│   ├── page.tsx              landing (public)
│   ├── (auth)/               login, register, forgot-password (split layout)
│   ├── onboarding/           "complete your profile" after registration
│   ├── (app)/                signed-in pages, wrapped by AppShell
│   │   ├── dashboard/        latest result, trends, recent lab tests
│   │   ├── assessment/       6-step form, prefilled from the last record
│   │   ├── assessments/[id]/ result
│   │   ├── history/          assessments, measures, comparison
│   │   ├── lab-tests/        HbA1c / fasting glucose, add, edit, delete
│   │   ├── profile/          profile, password, theme, delete account
│   │   └── admin/            user management (ADMIN only)
│   └── globals.css           design system: tokens (light/dark) + components
├── components/               ui/ (fields, gauge, badges, dialog...), layout/, profile/, history/
├── context/                  AuthContext (JWT + profile), ThemeContext
└── lib/
    ├── api.ts                fetch wrapper + one object per backend controller
    ├── types.ts              types mirroring the backend DTOs
    ├── assessment.ts         form steps, ranges and skip patterns (same rules as the backend)
    ├── labels.ts             French labels for API enums
    └── format.ts, useLoad.ts
```

## Notes

- The JWT is kept in `localStorage`; a 401 from the API signs the user out.
- Styling is plain CSS with the design tokens (`.dark` on `<html>` switches the theme).
- While the backend uses the static model, results show the "Modèle en aperçu" state (probability 0 %).
