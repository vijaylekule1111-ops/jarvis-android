# JARVIS OpenAI backend

This repository includes a Vercel serverless endpoint at `/api/chat`. The OpenAI API key is read only from the server environment variable `OPENAI_API_KEY`; it must never be placed in Android source code or committed to Git.

## Deploy

1. Sign in to Vercel and import this GitHub repository.
2. Keep the project root set to the repository root. No build command is required for this API-only deployment.
3. In Vercel Project Settings → Environment Variables, add:
   - Name: `OPENAI_API_KEY`
   - Value: your OpenAI secret key (enter it directly in Vercel; do not send it in chat or commit it).
4. Optionally add `OPENAI_MODEL` with a model available to your OpenAI API project. The default in the code is `gpt-6.2-astra`.
5. Deploy. The endpoint will be `https://YOUR-VERCEL-DOMAIN/api/chat`.

## Request format

POST JSON:

```json
{
  "messages": [
    { "role": "user", "content": "नमस्कार JARVIS" }
  ]
}
```

Success response:

```json
{ "reply": "नमस्कार! मी कशी मदत करू?" }
```

The endpoint limits message count and length and includes a basic per-instance request throttle. This in-memory throttle is best-effort and is not a substitute for a persistent rate limiter or provider-side spending controls. Before sharing the app publicly, add stronger abuse protection and monitor API usage. Keep your API key private.


## Live web search (Serper only)

All four APKs use the same backend, so one Serper API key enables live search for JARVIS, ULTRON, MAYA, and BIJLI.

1. Create or sign in to your account at [Serper](https://serper.dev/) and copy your API key.
2. In Vercel Project Settings → Environment Variables, add:
   - Name: `SERPER_API_KEY`
   - Value: your Serper API key
3. Apply it to the Production environment (and Preview too if you test preview deployments).
4. Redeploy the Vercel backend.

The backend uses Serper's Google web-search endpoint for general current information and its news endpoint for news/current-affairs queries. It requests India-focused English results. The key remains server-side; never put it in Android source code, APK assets, GitHub commits, or chat.

No Brave or Tavily key is required. If Serper is not configured, returns an error, or provides no usable results, the assistant must disclose that live search could not be verified rather than invent current facts. Stable everyday questions continue directly to the AI without a web search.

Serper usage is subject to the account's current quota and pricing. Check the Serper dashboard before relying on paid usage.
