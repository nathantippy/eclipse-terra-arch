Status: DRAFT for Nathan's review, 2026-12-17. Nathan approves or changes each choice and reason.

# ADR 0004: Deploy target is the Eclipse update site and the product

## Context

The feature update URL is `https://terraarch.net/update`. The line is `terra-arch-feature/feature.xml:9`.

Profile `image-updates` uploads the p2 repository to S3 bucket `terraarch.net`. The bucket line is `update-repo/pom.xml:124`. The path is `update` at `update-repo/pom.xml:125`. The region is `us-east-2` at `update-repo/pom.xml:122`.

Profile `image-updates-and-lts` uses the same bucket at `update-repo/pom.xml:163`. It uploads to `update` and to `update-lts`. The profile id is at `update-repo/pom.xml:135`.

The parent modules include `update-repo` at `pom.xml:257` and `build-product` at `pom.xml:258`.

The product file sets name `Terra Architect` and uid `terraarch`. The line is `build-product/terraarch.product:3`.

`build-product/pom.xml:83` uses `tycho-p2-director-plugin`. The product id in that file is `terraarch` at `build-product/pom.xml:107`.

`scripts/local-run.sh:23` starts the built product under `build-product/target/products/terraarch/linux/gtk/x86_64/terraarch`.

`README.md:4` says the plugin is in the Eclipse Marketplace. No other file in this repo names the Marketplace.

The preference page shows the update URL as label text at `TerraArchPreferencesPages.java:210`. The plugin Java does not open that URL. The p2 import at `TerraArchActivator.java:27` is a comment.

## Decision

Ship the editor as an Eclipse p2 site in bucket `terraarch.net`, and as the standalone product built by `build-product`.

The Marketplace sentence stays a README fact. This repo has no Marketplace listing file.

## Rejected choices

Proposal: ship only the standalone product. Proposed reason, Nathan to confirm: `feature.xml:9` sets an update URL, and `update-repo/pom.xml` uploads a p2 repository to the bucket.

Proposal: ship only the p2 site and drop the product. Proposed reason, Nathan to confirm: `build-product/pom.xml:107` materializes product id `terraarch`, and `scripts/local-run.sh` starts that product.

## Consequences

The feature record points Eclipse at `https://terraarch.net/update`. The product build writes a separate application. The plugin Java does not download the update site.

## Date

2026-12-17 (draft).
