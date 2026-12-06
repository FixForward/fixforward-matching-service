# Eligibility and deterministic ranking

## Hard eligibility gates
A provider/technician candidate is excluded unless all of the following are true:
1. Provider is active and verification status is exactly `VERIFIED`.
2. Provider explicitly supports the requested product category.
3. At least one active technician belongs to that provider.
4. Technician has every required skill (case-insensitive, trimmed exact skill-name comparison).
5. Provider has an active service area matching the request city and state; a service-area postal code, when present, must equal the request postal code.
6. Technician is available at the requested instant according to Provider Service's weekly availability and date-specific exceptions.

Missing or unavailable authoritative data fails closed: it cannot produce an eligible candidate.

## Ordering
Eligible provider results are sorted by:
1. Highest minimum expertise level across the required skills (EXPERT > ADVANCED > INTERMEDIATE > BEGINNER).
2. Highest total years of experience across matched required skills.
3. Exact postal-code service-area match before city/state-only match.
4. Highest verified customer-feedback average, only when supplied by an authoritative feedback source; candidates with no feedback are ordered after candidates with feedback.
5. Highest review count.
6. Provider UUID ascending, then technician UUID ascending as the final stable tie-breakers.

This is lexicographic ordering, not an AI score. Identical inputs always produce identical ordering. The response includes the rule version (`rankingVersion=1`) for auditability.

## No eligible provider
A completed evaluation with zero candidates is a successful business outcome: persist `NO_ELIGIBLE_PROVIDERS`, an empty candidate list, the request/assessment identifiers, evaluation timestamp and rule version. Do not return 404 and do not fabricate a fallback provider.

## Known upstream dependency
Provider Service currently stores provider identity, technician skills, service areas, verification and weekly availability. Product-category capability and authoritative feedback must be exposed by Provider Service before those criteria can be fully enforced. Until then the matcher must fail closed for category eligibility and must not invent feedback.
