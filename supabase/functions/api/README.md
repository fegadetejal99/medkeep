# Catalog and history service

Deploy the api function and apply 20270101000001_catalog_history.sql after the base schema. The gateway must accept the Android client's project key for public catalog reads. Authenticated record requests also require a signed-in user's bearer token. Keep the service-role key off clients. Test access with two isolated staging families before enabling cloud writes.

Public endpoints include GET medicines/search?q=...&page=0, medicines/{id}, medicines/{id}/ingredients, medicines/{id}/aliases, medicine-forms, symptoms and symptoms/search?q=... under /functions/v1/api/. Search returns six matches per page. Product IDs resolve from cache or the source provider. RxNorm product details use structured ingredient and form data. Do not send symptom histories or patient identifiers to the provider search.

POST medicines/custom, POST medication-records, PATCH medication-records/{id} and GET medication-history/search require workspaceId and familyMemberId query parameters. The latter is the patient UUID. The history endpoint additionally accepts symptom, from, to and page. Start-date filters are inclusive. These endpoints use the existing authenticated RLS policies and an additional restrictive patient check. Android history search currently runs on local records. Cloud history search only covers records already stored on the server.

## Sources

RxNorm data come from the US National Library of Medicine, NIH, HHS. NLM has no responsibility for MedKeep and provides no endorsement. Use only non-proprietary RxNorm results. See [RxNorm APIs](https://lhncbc.nlm.nih.gov/RxNav/APIs/RxNormAPIs.html) and [service terms](https://lhncbc.nlm.nih.gov/RxNav/TermsofService.html). The local limiter is per worker. Configure shared egress limits below the provider cap for a multi-worker deployment.

The [openFDA license](https://open.fda.gov/license/) generally permits commercial use under CC0 with exceptions. This adapter reads NDC product metadata and omits device terminology. Source data may be incomplete. Check individual rights before redistributing a full dataset. Indian catalog providers remain disabled until a suitable license and authorized API are available.

Run `node --test qa/*.test.mjs` with Node 24 or later from the repository root. Stub providers exercise errors without consuming external quotas.


## Local product snapshot

Run `node scripts/catalog-snapshot.mjs` to refresh the Android asset from fixed public searches. Review product coverage, provenance and changes before committing. The bundle is a limited US sample. It contains no patient information. All records retain source IDs and fetch timestamps. An NDC entry does not establish FDA approval. The app keeps review corrections separately from the original ingredient list and does not calculate prescribed quantities.
