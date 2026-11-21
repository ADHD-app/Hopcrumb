# Hosting the helper model (owner steps)

> **Android, since 2026-11-21: Google Play hosts the models.** `hopcrumb.modelDelivery=aipack`: the release AAB carries
> two on-demand Play AI packs (`:aipack-helper-primary` 731 MB, `:aipack-helper-small` 229 MB). The install stays small;
> Play downloads one pack when the user taps Download for the helper. Before `./gradlew :androidApp:bundleRelease`, run
> `scripts/fetch-models.sh --aipacks` (puts the verified files in the pack modules; the build fails without them).
> Packs exist only in installs from Play (any test track) or `bundletool build-apks --local-testing`; debug APKs keep the
> side-load or `hopcrumb.modelBaseUrl`. The R2 steps below still apply to iOS and as an Android fallback (`=http`).

The helper download (LOCAL tier) needs the model files on an HTTPS server. Until AI packs (Play) and Background Assets
(Apple) can be tested, which needs the store accounts, the app downloads from your own bucket (plan §6.8 channels B
and D). Neither a Play Console nor an Apple Developer account is needed for this.

## 1. Create the bucket (Cloudflare R2, free at launch scale)

1. Make a Cloudflare account and open **R2** (it asks for a payment method; the free tier covers 10 GB of storage and
   R2 does not charge for downloads).
2. Create a bucket, e.g. `hopcrumb-models`.
3. **Settings → Custom domains → Connect**, e.g. `models.<your domain>`. That needs the domain on Cloudflare DNS. Use
   the custom domain, not the `r2.dev` URL: Cloudflare rate-limits `r2.dev` and doesn't recommend it for production.
4. Leave the bucket private to writes; reads go through the custom domain.

## 2. Upload the files

```bash
scripts/fetch-models.sh                 # both LFM2.5 files at the pinned commit (SHA-256 checked) + the licence text
npx wrangler login
npx wrangler r2 object put "hopcrumb-models/v1/LFM-Open-License-v1.0.txt" --file build/models/v1/LFM-Open-License-v1.0.txt \
  --remote --content-type "text/plain; charset=utf-8"
for f in build/models/v1/*.gguf; do
  npx wrangler r2 object put "hopcrumb-models/v1/$(basename "$f")" --file "$f" --remote \
    --content-type application/octet-stream --cache-control "public, max-age=31536000, immutable"
done
curl -sI "https://models.<your domain>/v1/LFM2.5-350M-Q4_K_M.gguf" | grep -iE "^(HTTP|content-length|etag|accept-ranges)"
curl -s -r 0-15 "https://models.<your domain>/v1/LFM2.5-350M-Q4_K_M.gguf" | xxd | head -1   # starts with "GGUF"
```

The licence text goes beside the files because we redistribute the model: LFM Open License §4(a) says every recipient
gets a copy. The app also shows the same text in About → Licences. `fetch-models.sh` fails if a model repo's `LICENSE`
ever differs from the copy the app bundles. Neither repo has a `NOTICE` file, so there is no extra attribution line.

## 3. Point the app at it

- Android: `hopcrumb.modelBaseUrl=https://models.<your domain>/v1/` in `gradle.properties`.
- iOS: the build setting `HOPCRUMB_MODEL_BASE_URL` (same value; set it in the Xcode project's build settings or pass it to
  `xcodebuild`). It fills `HopcrumbModelBaseURL` in `Info.plist`.

Without a URL, a release build shows no helper download at all. A new model version goes in a new folder (`v2/`) with a
new manifest `version`; never overwrite a published file, because phones resume partial downloads against its ETag.

## Later, once the store accounts exist

- Play: spike S5 tries AI packs (Google hosts the file, no bucket traffic). If it passes, set
  `hopcrumb.modelDelivery=aipack`. HTTP stays as the fallback.
- Apple: spike S5b tries Apple-hosted Background Assets, with the same fallback.
