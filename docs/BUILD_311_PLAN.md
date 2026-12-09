# Build #311 — Maharashtra News Quality

## Branch
`build-311-news-quality`, created from Build #310 commit `3468f51b9c8a82e44ffa272f78d9b60527ae6701`. The default branch and Production deployment remain untouched.

## Objective
Correct the defects observed in the user's Build #310 news response:
- repeated coverage of the same political event under different headlines;
- malformed or line-wrapped source links;
- relative search ages being presented as if they were publication dates;
- insufficiently distinct Maharashtra political stories.

## Planned changes
1. Deduplicate by both canonical URL and event/headline similarity, not URL alone.
2. Query more than one targeted search phrase and combine candidates before ranking/filtering, instead of stopping at the first non-empty result.
3. Keep original source URLs intact and display each URL on its own line as plain text, avoiding fragile nested Markdown link formatting in the Android renderer.
4. Show an exact publication date only when a valid full calendar date is present in provider metadata; otherwise explicitly label the relative age as search-index age, not publication date.
5. Keep source/publisher attribution tied to the returned result metadata; never infer a publisher from the URL unless verified.
6. Return up to five distinct, relevant results; do not pad when fewer qualify.
7. Include compact search diagnostics for preview testing without exposing credentials.

## Validation gates
- Syntax/CI succeeds.
- Test fixtures cover repeated-event headlines, different events sharing common political terms, URL preservation, relative dates, exact dates, entertainment exclusion, and fewer-than-five results.
- Preview runtime test checks actual JSON response and links before any Production promotion.
- Production remains unchanged unless the user explicitly approves a tested deployment.

## Non-goals
No APK UI redesign, permission changes, location tracking changes, image-search changes, or changes to the four app identities in this build.


## Added scope — public-person information mode
- Detect biographical and historical questions about named public figures separately from latest-news requests.
- Use the general web-search endpoint and multiple targeted queries, rather than the time-biased News endpoint.
- Prioritize official parliamentary, election, government, educational, and institutional records.
- Instruct the model not to invent election results, dates, committee memberships, constituency works, funds, or achievements.
- Require qualification or omission when important claims are not corroborated by independent reliable sources.
- Append the retrieved source URLs as plain text, and clearly state that a source list alone does not prove every claim.
- This is an evidence-quality improvement, not a guarantee of 100% accuracy. Preview runtime validation remains required.
