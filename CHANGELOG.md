# Changelog

## [1.94.0](https://github.com/didit-protocol/sdk-java/compare/v1.93.0...v1.94.0) (2027-01-02)


### Features

* **spec:** sync API spec 2027-01-02 ([c6fef32](https://github.com/didit-protocol/sdk-java/commit/c6fef32878ec980f18e0840070e63914035a342f))


### API changes that can break typed code

* **spec:** `POST /v3/phone/risk/` request body `tier`: enum value "social" removed ([c6fef32](https://github.com/didit-protocol/sdk-java/commit/c6fef32878ec980f18e0840070e63914035a342f))

## [1.93.0](https://github.com/didit-protocol/sdk-java/compare/v1.92.0...v1.93.0) (2027-01-01)


### Features

* **spec:** sync API spec 2026-12-26 ([0122200](https://github.com/didit-protocol/sdk-java/commit/01222006cb600125bc38631378d622c955669890))
* **spec:** sync API spec 2026-12-26 ([07d6435](https://github.com/didit-protocol/sdk-java/commit/07d64355799dac41881f0874ee9d13b18ee4a0ca))
* **spec:** sync API spec 2026-12-30 ([267498c](https://github.com/didit-protocol/sdk-java/commit/267498cadf9cbaf7ed738fcd9ceb20263e0fb8ac))
* **spec:** sync API spec 2026-12-30 ([0077920](https://github.com/didit-protocol/sdk-java/commit/0077920ebae06d8f41748ac6ff19c9a42a64515b))
* **spec:** sync API spec 2026-12-31 ([875447b](https://github.com/didit-protocol/sdk-java/commit/875447b92f48a127484c3ec0b1b45fd93631c3e9))
* **spec:** sync API spec 2026-12-31 ([2dc3a3a](https://github.com/didit-protocol/sdk-java/commit/2dc3a3a441cc5b429b51272e0ac96b5f86daca04))


### Bug Fixes

* batch Java releases and guard Maven Central uploads ([c873ed5](https://github.com/didit-protocol/sdk-java/commit/c873ed5c4d6a60b08a5db06c10755df0f86598d1))


### Performance Improvements

* **core:** avoid copying pagination history during traversal ([#431](https://github.com/didit-protocol/sdk-java/issues/431)) ([e7ba297](https://github.com/didit-protocol/sdk-java/commit/e7ba297bca54c01ebe12db82fa761e80df04ceb8))

## [1.92.0](https://github.com/didit-protocol/sdk-java/compare/v1.91.0...v1.92.0) (2026-12-26)


### Features

* **spec:** sync API spec 2026-12-26 ([a009e18](https://github.com/didit-protocol/sdk-java/commit/a009e18c7e4b8739c89a87d51bfde108809c1e0b))

## [1.91.0](https://github.com/didit-protocol/sdk-java/compare/v1.90.0...v1.91.0) (2026-12-26)


### Features

* **spec:** sync API spec 2026-12-25 ([baae9dd](https://github.com/didit-protocol/sdk-java/commit/baae9dd19f979a96ee9fa8c7a54937a601cc2991))
* **spec:** sync API spec 2026-12-26 ([ceee698](https://github.com/didit-protocol/sdk-java/commit/ceee698f5b7dbef2ff9584a7515acfbf3f35dc81))


### API changes that can break typed code

* **spec:** `POST /v3/poa/` response `poa.poa_parsed_address.formatted_address`: removed ([ceee698](https://github.com/didit-protocol/sdk-java/commit/ceee698f5b7dbef2ff9584a7515acfbf3f35dc81))
* **spec:** `POST /v3/poa/` response `poa.poa_parsed_address.raw_results`: removed ([ceee698](https://github.com/didit-protocol/sdk-java/commit/ceee698f5b7dbef2ff9584a7515acfbf3f35dc81))

## [1.90.0](https://github.com/didit-protocol/sdk-java/compare/v1.89.0...v1.90.0) (2026-12-25)


### Features

* **spec:** sync API spec 2026-12-25 ([575deb7](https://github.com/didit-protocol/sdk-java/commit/575deb7deec4991accf43499467c4f4feba0d486))

## [1.89.0](https://github.com/didit-protocol/sdk-java/compare/v1.88.0...v1.89.0) (2026-12-24)


### Features

* **spec:** sync API spec 2026-12-24 ([9bfe468](https://github.com/didit-protocol/sdk-java/commit/9bfe468141ad1082057dcb2bb97ad3c926e1c32d))

## [1.88.0](https://github.com/didit-protocol/sdk-java/compare/v1.87.0...v1.88.0) (2026-12-24)


### Features

* **spec:** sync API spec 2026-12-24 ([8614bec](https://github.com/didit-protocol/sdk-java/commit/8614bec170be102e74ddfe1ede4f620f20586a9d))

## [1.87.0](https://github.com/didit-protocol/sdk-java/compare/v1.86.0...v1.87.0) (2026-12-24)


### Features

* **spec:** sync API spec 2026-12-24 ([ec223cb](https://github.com/didit-protocol/sdk-java/commit/ec223cbe4f3dfdac7dc07f0319b067987cbb48d4))
* **spec:** sync API spec 2026-12-24 ([7d81895](https://github.com/didit-protocol/sdk-java/commit/7d8189586ea814d8d9056d758514db5206c01ac6))

## [1.86.0](https://github.com/didit-protocol/sdk-java/compare/v1.85.0...v1.86.0) (2026-12-24)


### Features

* **spec:** sync API spec 2026-12-24 ([c9ace09](https://github.com/didit-protocol/sdk-java/commit/c9ace09bdc10e575b6358a3e3894060693067288))


### API changes that can break typed code

* **spec:** `GET /v3/session/{sessionId}/decision/` response `signatures[].documents[].fields[].value_unavailable_reason`: enum value "source_empty" removed ([c9ace09](https://github.com/didit-protocol/sdk-java/commit/c9ace09bdc10e575b6358a3e3894060693067288))
* **spec:** `POST /v3/session/{sessionId}/signatures/{nodeId}/signers/{signerId}/resend/` response `signatures[].documents[].fields[].value_unavailable_reason`: enum value "source_empty" removed ([c9ace09](https://github.com/didit-protocol/sdk-java/commit/c9ace09bdc10e575b6358a3e3894060693067288))
* **spec:** `POST /v3/session/{sessionId}/signatures/{nodeId}/validate/` response `signatures[].documents[].fields[].value_unavailable_reason`: enum value "source_empty" removed ([c9ace09](https://github.com/didit-protocol/sdk-java/commit/c9ace09bdc10e575b6358a3e3894060693067288))
* **spec:** `POST /v3/session/{sessionId}/signatures/{nodeId}/void/` response `signatures[].documents[].fields[].value_unavailable_reason`: enum value "source_empty" removed ([c9ace09](https://github.com/didit-protocol/sdk-java/commit/c9ace09bdc10e575b6358a3e3894060693067288))
* **spec:** `POST /v3/session/import-shared/` response `signatures[].documents[].fields[].value_unavailable_reason`: enum value "source_empty" removed ([c9ace09](https://github.com/didit-protocol/sdk-java/commit/c9ace09bdc10e575b6358a3e3894060693067288))

## [1.85.0](https://github.com/didit-protocol/sdk-java/compare/v1.84.0...v1.85.0) (2026-12-23)


### Features

* **spec:** sync API spec 2026-12-23 ([f8db212](https://github.com/didit-protocol/sdk-java/commit/f8db212914599050f4b1323735f903aa8c2845be))

## [1.84.0](https://github.com/didit-protocol/sdk-java/compare/v1.83.0...v1.84.0) (2026-12-23)


### Features

* **spec:** sync API spec 2026-12-23 ([52be0a1](https://github.com/didit-protocol/sdk-java/commit/52be0a11142020fe2b56735a25e03312d10b1afe))


### API changes that can break typed code

* **spec:** `POST /v3/id-verification/` response `id_verification.barcodes[].data_raw`: removed ([52be0a1](https://github.com/didit-protocol/sdk-java/commit/52be0a11142020fe2b56735a25e03312d10b1afe))

## [1.83.0](https://github.com/didit-protocol/sdk-java/compare/v1.82.0...v1.83.0) (2026-12-23)


### Features

* **spec:** sync API spec 2026-12-23 ([bd5e8fd](https://github.com/didit-protocol/sdk-java/commit/bd5e8fd5d1736ee36c78036b3e98416c96ead6e5))

## [1.82.0](https://github.com/didit-protocol/sdk-java/compare/v1.81.0...v1.82.0) (2026-12-22)


### Features

* **spec:** sync API spec 2026-12-22 ([a3362ae](https://github.com/didit-protocol/sdk-java/commit/a3362aec0b000b173efa0571dc54b839c4b71f37))

## [1.81.0](https://github.com/didit-protocol/sdk-java/compare/v1.80.0...v1.81.0) (2026-12-22)


### Features

* **spec:** sync API spec 2026-12-22 ([12df44a](https://github.com/didit-protocol/sdk-java/commit/12df44a3fb08b8b1d6a0e8a6db2427d78c005c52))

## [1.80.0](https://github.com/didit-protocol/sdk-java/compare/v1.79.0...v1.80.0) (2026-12-22)


### Features

* **spec:** sync API spec 2026-12-22 ([3f3261f](https://github.com/didit-protocol/sdk-java/commit/3f3261f8a4753dd967aa3a155c1ea258be062bb1))


### API changes that can break typed code

* **spec:** `GET /v3/session/{sessionId}/decision/` response `signatures[].signer.name_source`: enum value "verified_id" removed ([3f3261f](https://github.com/didit-protocol/sdk-java/commit/3f3261f8a4753dd967aa3a155c1ea258be062bb1))
* **spec:** `POST /v3/session/{sessionId}/signatures/{nodeId}/signers/{signerId}/resend/` response `signatures[].signer.name_source`: enum value "verified_id" removed ([3f3261f](https://github.com/didit-protocol/sdk-java/commit/3f3261f8a4753dd967aa3a155c1ea258be062bb1))
* **spec:** `POST /v3/session/{sessionId}/signatures/{nodeId}/validate/` response `signatures[].signer.name_source`: enum value "verified_id" removed ([3f3261f](https://github.com/didit-protocol/sdk-java/commit/3f3261f8a4753dd967aa3a155c1ea258be062bb1))
* **spec:** `POST /v3/session/{sessionId}/signatures/{nodeId}/void/` response `signatures[].signer.name_source`: enum value "verified_id" removed ([3f3261f](https://github.com/didit-protocol/sdk-java/commit/3f3261f8a4753dd967aa3a155c1ea258be062bb1))
* **spec:** `POST /v3/session/` response `signers[].name`: can now be null ([3f3261f](https://github.com/didit-protocol/sdk-java/commit/3f3261f8a4753dd967aa3a155c1ea258be062bb1))
* **spec:** `POST /v3/session/import-shared/` response `signatures[].signer.name_source`: enum value "verified_id" removed ([3f3261f](https://github.com/didit-protocol/sdk-java/commit/3f3261f8a4753dd967aa3a155c1ea258be062bb1))

## [1.79.0](https://github.com/didit-protocol/sdk-java/compare/v1.78.0...v1.79.0) (2026-12-22)


### Features

* **spec:** sync API spec 2026-12-22 ([7dde721](https://github.com/didit-protocol/sdk-java/commit/7dde721be922e63a5bb12bc46a811aa025f2d067))

## [1.78.0](https://github.com/didit-protocol/sdk-java/compare/v1.77.0...v1.78.0) (2026-12-21)


### Features

* **spec:** sync API spec 2026-12-21 ([d1ba285](https://github.com/didit-protocol/sdk-java/commit/d1ba28599daa097cfadecf051f3a07e4a573963e))


### API changes that can break typed code

* **spec:** `GET /v3/session/{sessionId}/decision/` response `signatures[].documents[].fields[].role`: can now be null ([d1ba285](https://github.com/didit-protocol/sdk-java/commit/d1ba28599daa097cfadecf051f3a07e4a573963e))
* **spec:** `POST /v3/session/{sessionId}/signatures/{nodeId}/validate/` response `signatures[].documents[].fields[].role`: can now be null ([d1ba285](https://github.com/didit-protocol/sdk-java/commit/d1ba28599daa097cfadecf051f3a07e4a573963e))
* **spec:** `POST /v3/session/import-shared/` response `signatures[].documents[].fields[].role`: can now be null ([d1ba285](https://github.com/didit-protocol/sdk-java/commit/d1ba28599daa097cfadecf051f3a07e4a573963e))

## [1.77.0](https://github.com/didit-protocol/sdk-java/compare/v1.76.0...v1.77.0) (2026-12-21)


### Features

* **spec:** sync API spec 2026-12-21 ([b12965a](https://github.com/didit-protocol/sdk-java/commit/b12965a582835a9d1123076f67dfa6d6fea178f6))

## [1.76.0](https://github.com/didit-protocol/sdk-java/compare/v1.75.0...v1.76.0) (2026-12-21)


### Features

* **spec:** sync API spec 2026-12-21 ([ea79880](https://github.com/didit-protocol/sdk-java/commit/ea798806fe0d74c76f6ca447f78353535ec5f782))

## [1.75.0](https://github.com/didit-protocol/sdk-java/compare/v1.74.0...v1.75.0) (2026-12-21)


### Features

* **spec:** sync API spec 2026-12-21 ([daeb93d](https://github.com/didit-protocol/sdk-java/commit/daeb93d1cb0f5e0544e1964d9d81a6d4af9b03ac))

## [1.74.0](https://github.com/didit-protocol/sdk-java/compare/v1.73.0...v1.74.0) (2026-12-20)


### Features

* **spec:** sync API spec 2026-12-20 ([adb60ee](https://github.com/didit-protocol/sdk-java/commit/adb60ee575e762c9c2355d13894cd9362b5ea211))


### API changes that can break typed code

* **spec:** `GET /v3/organization/bank-verification-coverage/{country}/` response `banks[].logo_url`: can now be null ([adb60ee](https://github.com/didit-protocol/sdk-java/commit/adb60ee575e762c9c2355d13894cd9362b5ea211))

## [1.73.0](https://github.com/didit-protocol/sdk-java/compare/v1.72.0...v1.73.0) (2026-12-20)


### Features

* **spec:** sync API spec 2026-12-20 ([8b88d7a](https://github.com/didit-protocol/sdk-java/commit/8b88d7a028d6f6eb792cc3aee3932c30e198374c))


### API changes that can break typed code

* **spec:** `GET /v3/session/{sessionId}/decision/` response `face_matches[].source_image`: can now be null ([8b88d7a](https://github.com/didit-protocol/sdk-java/commit/8b88d7a028d6f6eb792cc3aee3932c30e198374c))
* **spec:** `POST /v3/session/import-shared/` response `face_matches[].source_image`: can now be null ([8b88d7a](https://github.com/didit-protocol/sdk-java/commit/8b88d7a028d6f6eb792cc3aee3932c30e198374c))

## [1.72.0](https://github.com/didit-protocol/sdk-java/compare/v1.71.0...v1.72.0) (2026-12-20)


### Features

* **spec:** sync API spec 2026-12-20 ([038efef](https://github.com/didit-protocol/sdk-java/commit/038efefbbae545e278a1bc8bc43c2b58ece0ebc3))

## [1.71.0](https://github.com/didit-protocol/sdk-java/compare/v1.70.0...v1.71.0) (2026-12-20)


### Features

* **spec:** sync API spec 2026-12-20 ([103f334](https://github.com/didit-protocol/sdk-java/commit/103f334bd75687ed98a780b733d9474cb762f1ce))


### API changes that can break typed code

* **spec:** `GET /v3/session/{sessionId}/decision/` response `liveness_checks[].video_url`: can now be null ([103f334](https://github.com/didit-protocol/sdk-java/commit/103f334bd75687ed98a780b733d9474cb762f1ce))
* **spec:** `POST /v3/session/import-shared/` response `liveness_checks[].video_url`: can now be null ([103f334](https://github.com/didit-protocol/sdk-java/commit/103f334bd75687ed98a780b733d9474cb762f1ce))

## [1.70.0](https://github.com/didit-protocol/sdk-java/compare/v1.69.0...v1.70.0) (2026-12-20)


### Features

* **spec:** sync API spec 2026-12-20 ([9afedf8](https://github.com/didit-protocol/sdk-java/commit/9afedf8e63b4e9b9a64c7ad94f671003b3f51838))

## [1.69.0](https://github.com/didit-protocol/sdk-java/compare/v1.68.0...v1.69.0) (2026-12-20)


### Features

* **webhooks:** authenticate raw alerts before decoding ([6475ad4](https://github.com/didit-protocol/sdk-java/commit/6475ad4628c36ee12b07076c04509fc9dbca6265))

## [1.68.0](https://github.com/didit-protocol/sdk-java/compare/v1.67.1...v1.68.0) (2026-12-19)


### Features

* **spec:** sync API spec 2026-12-19 ([d6965ac](https://github.com/didit-protocol/sdk-java/commit/d6965acb418173d72781b622bdcf75086cbf9084))

## [1.67.1](https://github.com/didit-protocol/sdk-java/compare/v1.67.0...v1.67.1) (2026-12-19)


### Bug Fixes

* **ci:** mark a failed spec sync's draft ready once its checks pass ([363d5b1](https://github.com/didit-protocol/sdk-java/commit/363d5b18de4e3d1b13c261de24b28a1d6a85872f))

## [1.67.0](https://github.com/didit-protocol/sdk-java/compare/v1.66.0...v1.67.0) (2026-12-19)


### Features

* **spec:** sync API spec 2026-12-19 ([1abaf90](https://github.com/didit-protocol/sdk-java/commit/1abaf90ac9f767386add5e91290cf4b03275cc6c))

## [1.66.0](https://github.com/didit-protocol/sdk-java/compare/v1.65.0...v1.66.0) (2026-12-18)


### Features

* **spec:** sync API spec 2026-12-18 ([f54b23a](https://github.com/didit-protocol/sdk-java/commit/f54b23a58a4a84d66f6bd6662ecc916ab43a3567))

## [1.65.0](https://github.com/didit-protocol/sdk-java/compare/v1.64.0...v1.65.0) (2026-12-18)


### Features

* **spec:** sync API spec 2026-12-18 ([c4a4df3](https://github.com/didit-protocol/sdk-java/commit/c4a4df3475a2ffebf133a1bb29f0ed890de48b40))

## [1.64.0](https://github.com/didit-protocol/sdk-java/compare/v1.63.0...v1.64.0) (2026-12-17)


### Features

* **spec:** sync API spec 2026-12-17 ([b9e5516](https://github.com/didit-protocol/sdk-java/commit/b9e5516a2ba85450516e947c79e337c88b1f58b0))

## [1.63.0](https://github.com/didit-protocol/sdk-java/compare/v1.62.0...v1.63.0) (2026-12-17)


### Features

* **spec:** sync API spec 2026-12-17 ([c07bc16](https://github.com/didit-protocol/sdk-java/commit/c07bc16bac92d76e8712ef7adeea1e37f5a0ff89))
* **webhooks:** read connection_ids from bank.link events ([5148534](https://github.com/didit-protocol/sdk-java/commit/5148534485aaae8ffaa0e5eb882eb8c267aa48d2))
* **webhooks:** read connection_ids from bank.link events ([be8b76c](https://github.com/didit-protocol/sdk-java/commit/be8b76c3899e16adc6e92bdb573423f1a7cd6847))

## [1.62.0](https://github.com/didit-protocol/sdk-java/compare/v1.61.0...v1.62.0) (2026-12-16)


### Features

* **spec:** sync API spec 2026-12-16 ([cffa1d1](https://github.com/didit-protocol/sdk-java/commit/cffa1d14343d0c2e5b37ac6cbb29d45103583272))

## [1.61.0](https://github.com/didit-protocol/sdk-java/compare/v1.60.0...v1.61.0) (2026-12-16)


### Features

* **spec:** sync API spec 2026-12-16 ([787e9db](https://github.com/didit-protocol/sdk-java/commit/787e9db38a673a7b3a33beeea0a6abc5c476c404))

## [1.60.0](https://github.com/didit-protocol/sdk-java/compare/v1.59.0...v1.60.0) (2026-12-14)


### Features

* **spec:** sync API spec 2026-12-14 ([564e88f](https://github.com/didit-protocol/sdk-java/commit/564e88f50006eb42ea19fe88e065603061652b4d))

## [1.59.0](https://github.com/didit-protocol/sdk-java/compare/v1.58.0...v1.59.0) (2026-12-12)


### Features

* **spec:** sync API spec 2026-12-12 ([e7a9c7c](https://github.com/didit-protocol/sdk-java/commit/e7a9c7c9ad235cfd6e1fab544d7dcb2f51229dea))

## [1.58.0](https://github.com/didit-protocol/sdk-java/compare/v1.57.0...v1.58.0) (2026-12-12)


### Features

* **spec:** sync API spec 2026-12-12 ([57760bb](https://github.com/didit-protocol/sdk-java/commit/57760bbfc6e7426265d8f4d4554b19a13e484fcf))

## [1.57.0](https://github.com/didit-protocol/sdk-java/compare/v1.56.0...v1.57.0) (2026-12-11)


### Features

* **spec:** sync API spec 2026-12-11 ([135c452](https://github.com/didit-protocol/sdk-java/commit/135c45204c06c1ea38ed045f6896eb62f474f2e0))

## [1.56.0](https://github.com/didit-protocol/sdk-java/compare/v1.55.0...v1.56.0) (2026-12-10)


### Features

* **spec:** sync API spec 2026-12-08 ([15acc75](https://github.com/didit-protocol/sdk-java/commit/15acc75a1d3e880b548729bfa53d5be77c4e4539))

## [1.55.0](https://github.com/didit-protocol/sdk-java/compare/v1.54.0...v1.55.0) (2026-12-08)


### Features

* **spec:** sync API spec 2026-12-08 ([87408e9](https://github.com/didit-protocol/sdk-java/commit/87408e9f181860d0e750895af7a413db78001060))

## [1.54.0](https://github.com/didit-protocol/sdk-java/compare/v1.53.0...v1.54.0) (2026-12-08)


### Features

* **spec:** sync API spec 2026-12-08 ([6428f18](https://github.com/didit-protocol/sdk-java/commit/6428f18040ddb77a084db106b957df429acd532c))

## [1.53.0](https://github.com/didit-protocol/sdk-java/compare/v1.52.0...v1.53.0) (2026-12-06)


### Features

* **spec:** sync API spec 2026-12-06 ([10a0114](https://github.com/didit-protocol/sdk-java/commit/10a0114b40df4f7956d648fb95835babcf432bc1))

## [1.52.0](https://github.com/didit-protocol/sdk-java/compare/v1.51.0...v1.52.0) (2026-12-06)


### Features

* **spec:** sync API spec 2026-12-06 ([9525d53](https://github.com/didit-protocol/sdk-java/commit/9525d5397617086add8e7d6589ae522380901946))

## [1.51.0](https://github.com/didit-protocol/sdk-java/compare/v1.50.0...v1.51.0) (2026-12-06)


### Features

* **spec:** sync API spec 2026-12-06 ([256231b](https://github.com/didit-protocol/sdk-java/commit/256231b0d6987fc294a63a78b6d1050df5b2cbc9))

## [1.50.0](https://github.com/didit-protocol/sdk-java/compare/v1.49.0...v1.50.0) (2026-12-01)


### Features

* **spec:** sync API spec 2026-12-01 ([cb1501c](https://github.com/didit-protocol/sdk-java/commit/cb1501c0dd6852e35c3ae273a21402f8c330213d))

## [1.49.0](https://github.com/didit-protocol/sdk-java/compare/v1.48.0...v1.49.0) (2026-11-30)


### Features

* **spec:** sync API spec 2026-11-30 ([6985c21](https://github.com/didit-protocol/sdk-java/commit/6985c2120941538600f41f6f53877db2ff401ace))

## [1.48.0](https://github.com/didit-protocol/sdk-java/compare/v1.47.0...v1.48.0) (2026-11-29)


### Features

* **spec:** sync API spec 2026-11-29 ([491ed94](https://github.com/didit-protocol/sdk-java/commit/491ed94655334386cc2e596a951e766ad4cb8b59))

## [1.47.0](https://github.com/didit-protocol/sdk-java/compare/v1.46.0...v1.47.0) (2026-11-28)


### Features

* **spec:** sync API spec 2026-11-28 ([c3a4697](https://github.com/didit-protocol/sdk-java/commit/c3a46976133fd3536c4409d3d88aaee76b2e8494))

## [1.46.0](https://github.com/didit-protocol/sdk-java/compare/v1.45.0...v1.46.0) (2026-11-28)


### Features

* **spec:** sync API spec 2026-11-28 ([57f64e0](https://github.com/didit-protocol/sdk-java/commit/57f64e013d9908dd6d8cc50a2289812fc21af0f8))

## [1.45.0](https://github.com/didit-protocol/sdk-java/compare/v1.44.0...v1.45.0) (2026-11-28)


### Features

* **spec:** sync API spec 2026-11-25 ([64f423d](https://github.com/didit-protocol/sdk-java/commit/64f423d30d9cf37a88315fd1f5440097415e40ee))
* **spec:** sync API spec 2026-11-25 ([c4f1c80](https://github.com/didit-protocol/sdk-java/commit/c4f1c806ff8ea258cbdfcb78481995b17dccf062))
* **spec:** sync API spec 2026-11-25 ([20aed2d](https://github.com/didit-protocol/sdk-java/commit/20aed2d10116c7c4350e82a1efce95444271db83))
* **spec:** sync API spec 2026-11-25 ([3518c0d](https://github.com/didit-protocol/sdk-java/commit/3518c0d3c4fd1266e3196e6d2c39f3ca7a72485f))
* **spec:** sync API spec 2026-11-25 ([183a620](https://github.com/didit-protocol/sdk-java/commit/183a6208edd4c71039b42ff7c12bca8674ea12af))
* **spec:** sync API spec 2026-11-25 ([853de41](https://github.com/didit-protocol/sdk-java/commit/853de41a73201250a306b6cc65a901c43ba30f68))
* **spec:** sync API spec 2026-11-25 ([6dd3ae8](https://github.com/didit-protocol/sdk-java/commit/6dd3ae89476efc34885b5d607e4b7979529ae90c))
* **spec:** sync API spec 2026-11-25 ([3611d12](https://github.com/didit-protocol/sdk-java/commit/3611d127d6a1635abd1feccb3a3a6fb25009ee72))
* **spec:** sync API spec 2026-11-26 ([31c7d2a](https://github.com/didit-protocol/sdk-java/commit/31c7d2ab1e492245fa979537127a408d37a40623))
* **spec:** sync API spec 2026-11-26 ([9f0e21a](https://github.com/didit-protocol/sdk-java/commit/9f0e21a639c3c0b363db091d1b9765f687f5654f))
* **spec:** sync API spec 2026-11-27 ([719594c](https://github.com/didit-protocol/sdk-java/commit/719594c6a66650c3c5c00ddfec0040da57955785))
* **spec:** sync API spec 2026-11-28 ([b2e760e](https://github.com/didit-protocol/sdk-java/commit/b2e760e82e8b8be469cc7c5bb2676836d11bb150))
* **webhooks:** Bank link and connection event fields (renews_connection_id, ends_at, unpaid) in the hand-written webhook events [sdk-java] ([#166](https://github.com/didit-protocol/sdk-java/issues/166)) ([83c9bab](https://github.com/didit-protocol/sdk-java/commit/83c9babd7c0217cd83792048745fcd4d141ef3b3))


### API changes that can break typed code

* **spec:** `GET /v1/sandbox/scenarios/` response `sample_identity.documents[].document_name`: removed ([64f423d](https://github.com/didit-protocol/sdk-java/commit/64f423d30d9cf37a88315fd1f5440097415e40ee))
* **spec:** `GET /v3/sessions/` parameter `document_name` (query): removed ([64f423d](https://github.com/didit-protocol/sdk-java/commit/64f423d30d9cf37a88315fd1f5440097415e40ee))
* **spec:** `POST /v3/sessions/delete/` request body `filter_document_name`: removed ([64f423d](https://github.com/didit-protocol/sdk-java/commit/64f423d30d9cf37a88315fd1f5440097415e40ee))

## [1.44.0](https://github.com/didit-protocol/sdk-java/compare/v1.43.0...v1.44.0) (2026-11-24)


### Features

* **spec:** sync API spec 2026-11-24 ([f22a40e](https://github.com/didit-protocol/sdk-java/commit/f22a40e4acafd4a7720b1552de6983e52e9a9fbc))

## [1.43.0](https://github.com/didit-protocol/sdk-java/compare/v1.42.0...v1.43.0) (2026-11-24)


### Features

* **spec:** sync API spec 2026-11-24 ([ccad6ff](https://github.com/didit-protocol/sdk-java/commit/ccad6ff46f5600a28071f756fcb0e9b505bf631d))

## [1.42.0](https://github.com/didit-protocol/sdk-java/compare/v1.41.0...v1.42.0) (2026-11-24)


### Features

* **spec:** sync API spec 2026-11-24 ([b6d1a1c](https://github.com/didit-protocol/sdk-java/commit/b6d1a1ce116a0a7bb90f9b534c129ae903e83da1))

## [1.41.0](https://github.com/didit-protocol/sdk-java/compare/v1.40.0...v1.41.0) (2026-11-24)


### Features

* **spec:** sync API spec 2026-11-24 ([f72f090](https://github.com/didit-protocol/sdk-java/commit/f72f090b255e0fafa3652084d5674cd621ea671b))

## [1.40.0](https://github.com/didit-protocol/sdk-java/compare/v1.39.0...v1.40.0) (2026-11-24)


### Features

* **spec:** sync API spec 2026-11-24 ([d41d539](https://github.com/didit-protocol/sdk-java/commit/d41d539606673dca95e91c6316d996e2fbdf867b))

## [1.39.0](https://github.com/didit-protocol/sdk-java/compare/v1.38.1...v1.39.0) (2026-11-24)


### Features

* **spec:** sync API spec 2026-11-24 ([d33f381](https://github.com/didit-protocol/sdk-java/commit/d33f38171af0c80702dcb1697d3bd2ce1e3d5c94))


### API changes that can break typed code

* **spec:** `GET /v3/phone/network/registrations/{registration_id}/` response `test_numbers[].test_access`: removed ([d33f381](https://github.com/didit-protocol/sdk-java/commit/d33f38171af0c80702dcb1697d3bd2ce1e3d5c94))
* **spec:** `GET /v3/phone/network/registrations/{registration_id}/` response `test_numbers[].verification_id`: removed ([d33f381](https://github.com/didit-protocol/sdk-java/commit/d33f38171af0c80702dcb1697d3bd2ce1e3d5c94))
* **spec:** `POST /v3/phone/check/` request body `code`: now required ([d33f381](https://github.com/didit-protocol/sdk-java/commit/d33f38171af0c80702dcb1697d3bd2ce1e3d5c94))
* **spec:** `POST /v3/phone/check/` request body `phone_number`: now required ([d33f381](https://github.com/didit-protocol/sdk-java/commit/d33f38171af0c80702dcb1697d3bd2ce1e3d5c94))
* **spec:** `POST /v3/phone/check/` request body: type changed from any to object ([d33f381](https://github.com/didit-protocol/sdk-java/commit/d33f38171af0c80702dcb1697d3bd2ce1e3d5c94))
* **spec:** `POST /v3/phone/check/` request body: type changed: 1 anyOf variant(s) removed ([d33f381](https://github.com/didit-protocol/sdk-java/commit/d33f38171af0c80702dcb1697d3bd2ce1e3d5c94))
* **spec:** `POST /v3/phone/check/` response `status`: no longer always present ([d33f381](https://github.com/didit-protocol/sdk-java/commit/d33f38171af0c80702dcb1697d3bd2ce1e3d5c94))
* **spec:** `POST /v3/phone/check/` response: type changed: 1 oneOf variant(s) removed ([d33f381](https://github.com/didit-protocol/sdk-java/commit/d33f38171af0c80702dcb1697d3bd2ce1e3d5c94))
* **spec:** `POST /v3/phone/factors/` response `status`: enum value "disabled" removed ([d33f381](https://github.com/didit-protocol/sdk-java/commit/d33f38171af0c80702dcb1697d3bd2ce1e3d5c94))
* **spec:** `POST /v3/phone/factors/` response `status`: enum value "verified" removed ([d33f381](https://github.com/didit-protocol/sdk-java/commit/d33f38171af0c80702dcb1697d3bd2ce1e3d5c94))
* **spec:** `POST /v3/phone/network/registrations/{registration_id}/test-numbers/` response `status`: enum value "verified" removed ([d33f381](https://github.com/didit-protocol/sdk-java/commit/d33f38171af0c80702dcb1697d3bd2ce1e3d5c94))
* **spec:** `POST /v3/phone/network/registrations/` response `test_numbers[].test_access`: removed ([d33f381](https://github.com/didit-protocol/sdk-java/commit/d33f38171af0c80702dcb1697d3bd2ce1e3d5c94))
* **spec:** `POST /v3/phone/network/registrations/` response `test_numbers[].verification_id`: removed ([d33f381](https://github.com/didit-protocol/sdk-java/commit/d33f38171af0c80702dcb1697d3bd2ce1e3d5c94))
* **spec:** `POST /v3/phone/sdk-keys/{key_id}/rotate/` response `status`: enum value "expiring" removed ([d33f381](https://github.com/didit-protocol/sdk-java/commit/d33f38171af0c80702dcb1697d3bd2ce1e3d5c94))
* **spec:** `POST /v3/phone/sdk-keys/{key_id}/rotate/` response `status`: enum value "revoked" removed ([d33f381](https://github.com/didit-protocol/sdk-java/commit/d33f38171af0c80702dcb1697d3bd2ce1e3d5c94))
* **spec:** `POST /v3/phone/silent/eligibility/` response `country`: can now be null ([d33f381](https://github.com/didit-protocol/sdk-java/commit/d33f38171af0c80702dcb1697d3bd2ce1e3d5c94))

## [1.38.1](https://github.com/didit-protocol/sdk-java/compare/v1.38.0...v1.38.1) (2026-11-24)


### Bug Fixes

* **codegen:** build a JsonNode for an untyped union variant in generated tests ([#146](https://github.com/didit-protocol/sdk-java/issues/146)) ([3d278d3](https://github.com/didit-protocol/sdk-java/commit/3d278d31755ad5b3db5f3c726a2fe98cbd57de92))

## [1.38.0](https://github.com/didit-protocol/sdk-java/compare/v1.37.0...v1.38.0) (2026-11-23)


### Features

* **spec:** sync API spec 2026-11-23 ([9139854](https://github.com/didit-protocol/sdk-java/commit/91398547270dfd0f498b48088ff96b10fbec4ce7))

## [1.37.0](https://github.com/didit-protocol/sdk-java/compare/v1.36.0...v1.37.0) (2026-11-23)


### Features

* **spec:** sync API spec 2026-11-23 ([7756908](https://github.com/didit-protocol/sdk-java/commit/7756908c06a970b168ef416c7651855e1ec2b819))


### API changes that can break typed code

* **spec:** `POST /v3/phone/check/` request body `(anyOf 1)`: type changed from object to any ([7756908](https://github.com/didit-protocol/sdk-java/commit/7756908c06a970b168ef416c7651855e1ec2b819))

## [1.36.0](https://github.com/didit-protocol/sdk-java/compare/v1.35.0...v1.36.0) (2026-11-23)


### Features

* **spec:** sync API spec 2026-11-23 ([5a1e7f2](https://github.com/didit-protocol/sdk-java/commit/5a1e7f245091775af8ddc6ae7e8bf04bc05e975b))

## [1.35.0](https://github.com/didit-protocol/sdk-java/compare/v1.34.0...v1.35.0) (2026-11-23)


### Features

* **spec:** sync API spec 2026-11-23 ([ed84ad7](https://github.com/didit-protocol/sdk-java/commit/ed84ad7b64f32a4424c76c3a67d93aae5d72b4ee))

## [1.34.0](https://github.com/didit-protocol/sdk-java/compare/v1.33.0...v1.34.0) (2026-11-23)


### Features

* **spec:** sync API spec 2026-11-23 ([458d86f](https://github.com/didit-protocol/sdk-java/commit/458d86fd641227bd2d4c73a6b204e210ae6aee82))

## [1.33.0](https://github.com/didit-protocol/sdk-java/compare/v1.32.0...v1.33.0) (2026-11-23)


### Features

* **spec:** sync API spec 2026-11-23 ([5bc44ca](https://github.com/didit-protocol/sdk-java/commit/5bc44caeffb68ee289145cb1f04748c1e2a3ef96))

## [1.32.0](https://github.com/didit-protocol/sdk-java/compare/v1.31.0...v1.32.0) (2026-11-23)


### Features

* **spec:** sync API spec 2026-11-23 ([36c3a4c](https://github.com/didit-protocol/sdk-java/commit/36c3a4c2c4dcc6b810ca84e311f9a677f148cea4))

## [1.31.0](https://github.com/didit-protocol/sdk-java/compare/v1.30.0...v1.31.0) (2026-11-23)


### Features

* **spec:** sync API spec 2026-11-23 ([f232a4a](https://github.com/didit-protocol/sdk-java/commit/f232a4a5eb3f3b816bede492c3484b5d62c7f3a7))

## [1.30.0](https://github.com/didit-protocol/sdk-java/compare/v1.29.0...v1.30.0) (2026-11-23)


### Features

* **bank:** Bank data operations and typed bank.* webhook events ([#108](https://github.com/didit-protocol/sdk-java/issues/108)) ([72eba70](https://github.com/didit-protocol/sdk-java/commit/72eba70f7a3a45cd7597119fb0231f19d61683b6))

## [1.29.0](https://github.com/didit-protocol/sdk-java/compare/v1.28.0...v1.29.0) (2026-11-22)


### Features

* **spec:** sync API spec 2026-11-22 ([5c7a9d4](https://github.com/didit-protocol/sdk-java/commit/5c7a9d443c8e3eff36c5515c5fea611e0a8ea09b))

## [1.28.0](https://github.com/didit-protocol/sdk-java/compare/v1.27.0...v1.28.0) (2026-11-22)


### Features

* **spec:** sync API spec 2026-11-22 ([477a1d5](https://github.com/didit-protocol/sdk-java/commit/477a1d59a826e0cd1ce0c3af85aa81e3a2f1fbad))

## [1.27.0](https://github.com/didit-protocol/sdk-java/compare/v1.26.0...v1.27.0) (2026-11-21)


### Features

* **spec:** sync API spec 2026-11-21 ([65d2521](https://github.com/didit-protocol/sdk-java/commit/65d2521d7f674fa16fc65d8158694e4c7bda2b0b))

## [1.26.0](https://github.com/didit-protocol/sdk-java/compare/v1.25.0...v1.26.0) (2026-11-21)


### Features

* **spec:** sync API spec 2026-11-21 ([2c29b22](https://github.com/didit-protocol/sdk-java/commit/2c29b22a6b441de8e5da4b614e505112e1c80ab8))

## [1.25.0](https://github.com/didit-protocol/sdk-java/compare/v1.24.0...v1.25.0) (2026-11-21)


### Features

* **spec:** sync API spec 2026-11-21 ([a91d96f](https://github.com/didit-protocol/sdk-java/commit/a91d96f568fe1c00099ab03852702d4903259b4c))

## [1.24.0](https://github.com/didit-protocol/sdk-java/compare/v1.23.0...v1.24.0) (2026-11-20)


### Features

* **spec:** sync API spec 2026-11-20 ([6db645a](https://github.com/didit-protocol/sdk-java/commit/6db645a23ea7b2a013f0cd46b5bd83ceb45cda44))

## [1.23.0](https://github.com/didit-protocol/sdk-java/compare/v1.22.0...v1.23.0) (2026-11-19)


### Features

* **spec:** sync API spec 2026-11-19 ([7aa5028](https://github.com/didit-protocol/sdk-java/commit/7aa5028d84c28fb92ff0032b0b4dae6e47f33208))

## [1.22.0](https://github.com/didit-protocol/sdk-java/compare/v1.21.0...v1.22.0) (2026-11-19)


### Features

* **spec:** sync API spec 2026-11-19 ([4f11e87](https://github.com/didit-protocol/sdk-java/commit/4f11e87b9a66521ed6ba3e9be3ba8b586c72253b))

## [1.21.0](https://github.com/didit-protocol/sdk-java/compare/v1.20.0...v1.21.0) (2026-11-18)


### Features

* **spec:** sync API spec 2026-11-18 ([47cf53c](https://github.com/didit-protocol/sdk-java/commit/47cf53c2c3395c531c2739da2350adc3b66d7ffd))

## [1.20.0](https://github.com/didit-protocol/sdk-java/compare/v1.19.0...v1.20.0) (2026-11-17)


### Features

* **spec:** sync API spec 2026-11-17 ([82fb7d8](https://github.com/didit-protocol/sdk-java/commit/82fb7d8f61b14c7953e0aca4e85f74b313c9e67f))

## [1.19.0](https://github.com/didit-protocol/sdk-java/compare/v1.18.0...v1.19.0) (2026-11-16)


### Features

* **spec:** sync API spec 2026-11-16 ([21bbae6](https://github.com/didit-protocol/sdk-java/commit/21bbae621400e84cd44806d47a0f8f5e271791e4))

## [1.18.0](https://github.com/didit-protocol/sdk-java/compare/v1.17.0...v1.18.0) (2026-11-14)


### Features

* **spec:** sync API spec 2026-11-14 ([519e4d5](https://github.com/didit-protocol/sdk-java/commit/519e4d58126421e86f89fa22ec82d2761f6a1e8e))


### Bug Fixes

* refuse an idempotency key that is not printable ASCII before any request ([#76](https://github.com/didit-protocol/sdk-java/issues/76)) ([894b718](https://github.com/didit-protocol/sdk-java/commit/894b7185f1b65547ab5132ac9ca10ab50c1e6a9d))

## [1.17.0](https://github.com/didit-protocol/sdk-java/compare/v1.16.0...v1.17.0) (2026-11-14)


### Features

* per-request idempotency key ([#59](https://github.com/didit-protocol/sdk-java/issues/59)) ([0a143f7](https://github.com/didit-protocol/sdk-java/commit/0a143f7ad4d05cc70e75a3c0e9c3a3cbe21e985b))

## [1.16.0](https://github.com/didit-protocol/sdk-java/compare/v1.15.0...v1.16.0) (2026-11-14)


### Features

* **spec:** sync API spec 2026-11-14 ([2187184](https://github.com/didit-protocol/sdk-java/commit/21871843fee1ba61f8053fe5dd985d2f6fbf3e0b))

## [1.15.0](https://github.com/didit-protocol/sdk-java/compare/v1.14.0...v1.15.0) (2026-11-14)


### Features

* **spec:** sync API spec 2026-11-14 ([f9c58c4](https://github.com/didit-protocol/sdk-java/commit/f9c58c42eb3d862f5844d208aa40ebd3571076bb))
* **spec:** sync API spec 2026-11-14 ([5d31dd8](https://github.com/didit-protocol/sdk-java/commit/5d31dd8bfd988f4ed17a621e608f16913fe2c8f3))

## [1.14.0](https://github.com/didit-protocol/sdk-java/compare/v1.13.0...v1.14.0) (2026-11-14)


### Features

* **spec:** sync API spec 2026-11-14 ([1fe7be8](https://github.com/didit-protocol/sdk-java/commit/1fe7be87b58e45e181519b13f3fe440b4700b846))

## [1.13.0](https://github.com/didit-protocol/sdk-java/compare/v1.12.0...v1.13.0) (2026-11-14)


### Features

* **spec:** sync API spec 2026-11-14 ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))


### API changes that can break typed code

* **spec:** `GET /v3/travel-rule/networks/` response `networks.gtr.connected`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/networks/` response `networks.gtr.platform_available`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/networks/` response `networks.gtr.reason`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/networks/` response `networks.gtr.routed_30d`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/networks/` response `networks.gtr.state`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/networks/` response `networks.gtr.vasps_reachable`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/networks/` response `networks.sygna.connected`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/networks/` response `networks.sygna.platform_available`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/networks/` response `networks.sygna.reason`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/networks/` response `networks.sygna.routed_30d`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/networks/` response `networks.sygna.state`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/networks/` response `networks.sygna.vasps_reachable`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/networks/` response `networks.trust.connected`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/networks/` response `networks.trust.platform_available`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/networks/` response `networks.trust.reason`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/networks/` response `networks.trust.routed_30d`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/networks/` response `networks.trust.state`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/networks/` response `networks.trust.vasps_reachable`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/networks/` response `networks.verifyvasp.connected`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/networks/` response `networks.verifyvasp.platform_available`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/networks/` response `networks.verifyvasp.reason`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/networks/` response `networks.verifyvasp.routed_30d`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/networks/` response `networks.verifyvasp.state`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/networks/` response `networks.verifyvasp.vasps_reachable`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/settings/` response `networks.gtr.connected`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/settings/` response `networks.gtr.platform_available`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/settings/` response `networks.gtr.reason`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/settings/` response `networks.gtr.routed_30d`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/settings/` response `networks.gtr.state`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/settings/` response `networks.gtr.vasps_reachable`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/settings/` response `networks.sygna.connected`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/settings/` response `networks.sygna.platform_available`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/settings/` response `networks.sygna.reason`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/settings/` response `networks.sygna.routed_30d`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/settings/` response `networks.sygna.state`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/settings/` response `networks.sygna.vasps_reachable`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/settings/` response `networks.trust.connected`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/settings/` response `networks.trust.platform_available`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/settings/` response `networks.trust.reason`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/settings/` response `networks.trust.routed_30d`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/settings/` response `networks.trust.state`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/settings/` response `networks.trust.vasps_reachable`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/settings/` response `networks.verifyvasp.connected`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/settings/` response `networks.verifyvasp.platform_available`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/settings/` response `networks.verifyvasp.reason`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/settings/` response `networks.verifyvasp.routed_30d`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/settings/` response `networks.verifyvasp.state`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/settings/` response `networks.verifyvasp.vasps_reachable`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/workspace/` response `settings.networks.gtr.connected`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/workspace/` response `settings.networks.gtr.platform_available`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/workspace/` response `settings.networks.gtr.reason`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/workspace/` response `settings.networks.gtr.routed_30d`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/workspace/` response `settings.networks.gtr.state`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/workspace/` response `settings.networks.gtr.vasps_reachable`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/workspace/` response `settings.networks.sygna.connected`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/workspace/` response `settings.networks.sygna.platform_available`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/workspace/` response `settings.networks.sygna.reason`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/workspace/` response `settings.networks.sygna.routed_30d`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/workspace/` response `settings.networks.sygna.state`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/workspace/` response `settings.networks.sygna.vasps_reachable`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/workspace/` response `settings.networks.trust.connected`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/workspace/` response `settings.networks.trust.platform_available`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/workspace/` response `settings.networks.trust.reason`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/workspace/` response `settings.networks.trust.routed_30d`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/workspace/` response `settings.networks.trust.state`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/workspace/` response `settings.networks.trust.vasps_reachable`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/workspace/` response `settings.networks.verifyvasp.connected`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/workspace/` response `settings.networks.verifyvasp.platform_available`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/workspace/` response `settings.networks.verifyvasp.reason`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/workspace/` response `settings.networks.verifyvasp.routed_30d`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/workspace/` response `settings.networks.verifyvasp.state`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `GET /v3/travel-rule/workspace/` response `settings.networks.verifyvasp.vasps_reachable`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/billing/` response `settings.networks.gtr.connected`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/billing/` response `settings.networks.gtr.platform_available`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/billing/` response `settings.networks.gtr.reason`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/billing/` response `settings.networks.gtr.routed_30d`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/billing/` response `settings.networks.gtr.state`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/billing/` response `settings.networks.gtr.vasps_reachable`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/billing/` response `settings.networks.sygna.connected`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/billing/` response `settings.networks.sygna.platform_available`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/billing/` response `settings.networks.sygna.reason`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/billing/` response `settings.networks.sygna.routed_30d`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/billing/` response `settings.networks.sygna.state`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/billing/` response `settings.networks.sygna.vasps_reachable`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/billing/` response `settings.networks.trust.connected`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/billing/` response `settings.networks.trust.platform_available`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/billing/` response `settings.networks.trust.reason`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/billing/` response `settings.networks.trust.routed_30d`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/billing/` response `settings.networks.trust.state`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/billing/` response `settings.networks.trust.vasps_reachable`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/billing/` response `settings.networks.verifyvasp.connected`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/billing/` response `settings.networks.verifyvasp.platform_available`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/billing/` response `settings.networks.verifyvasp.reason`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/billing/` response `settings.networks.verifyvasp.routed_30d`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/billing/` response `settings.networks.verifyvasp.state`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/billing/` response `settings.networks.verifyvasp.vasps_reachable`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/claim/` response `settings.networks.gtr.connected`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/claim/` response `settings.networks.gtr.platform_available`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/claim/` response `settings.networks.gtr.reason`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/claim/` response `settings.networks.gtr.routed_30d`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/claim/` response `settings.networks.gtr.state`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/claim/` response `settings.networks.gtr.vasps_reachable`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/claim/` response `settings.networks.sygna.connected`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/claim/` response `settings.networks.sygna.platform_available`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/claim/` response `settings.networks.sygna.reason`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/claim/` response `settings.networks.sygna.routed_30d`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/claim/` response `settings.networks.sygna.state`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/claim/` response `settings.networks.sygna.vasps_reachable`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/claim/` response `settings.networks.trust.connected`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/claim/` response `settings.networks.trust.platform_available`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/claim/` response `settings.networks.trust.reason`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/claim/` response `settings.networks.trust.routed_30d`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/claim/` response `settings.networks.trust.state`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/claim/` response `settings.networks.trust.vasps_reachable`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/claim/` response `settings.networks.verifyvasp.connected`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/claim/` response `settings.networks.verifyvasp.platform_available`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/claim/` response `settings.networks.verifyvasp.reason`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/claim/` response `settings.networks.verifyvasp.routed_30d`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/claim/` response `settings.networks.verifyvasp.state`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/claim/` response `settings.networks.verifyvasp.vasps_reachable`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/domain/confirm/` response `settings.networks.gtr.connected`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/domain/confirm/` response `settings.networks.gtr.platform_available`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/domain/confirm/` response `settings.networks.gtr.reason`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/domain/confirm/` response `settings.networks.gtr.routed_30d`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/domain/confirm/` response `settings.networks.gtr.state`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/domain/confirm/` response `settings.networks.gtr.vasps_reachable`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/domain/confirm/` response `settings.networks.sygna.connected`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/domain/confirm/` response `settings.networks.sygna.platform_available`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/domain/confirm/` response `settings.networks.sygna.reason`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/domain/confirm/` response `settings.networks.sygna.routed_30d`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/domain/confirm/` response `settings.networks.sygna.state`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/domain/confirm/` response `settings.networks.sygna.vasps_reachable`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/domain/confirm/` response `settings.networks.trust.connected`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/domain/confirm/` response `settings.networks.trust.platform_available`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/domain/confirm/` response `settings.networks.trust.reason`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/domain/confirm/` response `settings.networks.trust.routed_30d`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/domain/confirm/` response `settings.networks.trust.state`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/domain/confirm/` response `settings.networks.trust.vasps_reachable`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/domain/confirm/` response `settings.networks.verifyvasp.connected`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/domain/confirm/` response `settings.networks.verifyvasp.platform_available`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/domain/confirm/` response `settings.networks.verifyvasp.reason`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/domain/confirm/` response `settings.networks.verifyvasp.routed_30d`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/domain/confirm/` response `settings.networks.verifyvasp.state`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/domain/confirm/` response `settings.networks.verifyvasp.vasps_reachable`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/domain/dns/` response `settings.networks.gtr.connected`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/domain/dns/` response `settings.networks.gtr.platform_available`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/domain/dns/` response `settings.networks.gtr.reason`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/domain/dns/` response `settings.networks.gtr.routed_30d`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/domain/dns/` response `settings.networks.gtr.state`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/domain/dns/` response `settings.networks.gtr.vasps_reachable`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/domain/dns/` response `settings.networks.sygna.connected`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/domain/dns/` response `settings.networks.sygna.platform_available`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/domain/dns/` response `settings.networks.sygna.reason`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/domain/dns/` response `settings.networks.sygna.routed_30d`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/domain/dns/` response `settings.networks.sygna.state`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/domain/dns/` response `settings.networks.sygna.vasps_reachable`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/domain/dns/` response `settings.networks.trust.connected`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/domain/dns/` response `settings.networks.trust.platform_available`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/domain/dns/` response `settings.networks.trust.reason`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/domain/dns/` response `settings.networks.trust.routed_30d`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/domain/dns/` response `settings.networks.trust.state`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/domain/dns/` response `settings.networks.trust.vasps_reachable`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/domain/dns/` response `settings.networks.verifyvasp.connected`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/domain/dns/` response `settings.networks.verifyvasp.platform_available`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/domain/dns/` response `settings.networks.verifyvasp.reason`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/domain/dns/` response `settings.networks.verifyvasp.routed_30d`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/domain/dns/` response `settings.networks.verifyvasp.state`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `POST /v3/travel-rule/workspace/domain/dns/` response `settings.networks.verifyvasp.vasps_reachable`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `PUT /v3/travel-rule/settings/` response `networks.gtr.connected`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `PUT /v3/travel-rule/settings/` response `networks.gtr.platform_available`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `PUT /v3/travel-rule/settings/` response `networks.gtr.reason`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `PUT /v3/travel-rule/settings/` response `networks.gtr.routed_30d`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `PUT /v3/travel-rule/settings/` response `networks.gtr.state`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `PUT /v3/travel-rule/settings/` response `networks.gtr.vasps_reachable`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `PUT /v3/travel-rule/settings/` response `networks.sygna.connected`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `PUT /v3/travel-rule/settings/` response `networks.sygna.platform_available`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `PUT /v3/travel-rule/settings/` response `networks.sygna.reason`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `PUT /v3/travel-rule/settings/` response `networks.sygna.routed_30d`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `PUT /v3/travel-rule/settings/` response `networks.sygna.state`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `PUT /v3/travel-rule/settings/` response `networks.sygna.vasps_reachable`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `PUT /v3/travel-rule/settings/` response `networks.trust.connected`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `PUT /v3/travel-rule/settings/` response `networks.trust.platform_available`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `PUT /v3/travel-rule/settings/` response `networks.trust.reason`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `PUT /v3/travel-rule/settings/` response `networks.trust.routed_30d`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `PUT /v3/travel-rule/settings/` response `networks.trust.state`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `PUT /v3/travel-rule/settings/` response `networks.trust.vasps_reachable`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `PUT /v3/travel-rule/settings/` response `networks.verifyvasp.connected`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `PUT /v3/travel-rule/settings/` response `networks.verifyvasp.platform_available`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `PUT /v3/travel-rule/settings/` response `networks.verifyvasp.reason`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `PUT /v3/travel-rule/settings/` response `networks.verifyvasp.routed_30d`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `PUT /v3/travel-rule/settings/` response `networks.verifyvasp.state`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))
* **spec:** `PUT /v3/travel-rule/settings/` response `networks.verifyvasp.vasps_reachable`: can now be null ([443602d](https://github.com/didit-protocol/sdk-java/commit/443602d340b2b4f0e12b2f969dbf158a58d860af))

## [1.12.0](https://github.com/didit-protocol/sdk-java/compare/v1.11.0...v1.12.0) (2026-11-13)


### Features

* **spec:** sync API spec 2026-11-13 ([78a338a](https://github.com/didit-protocol/sdk-java/commit/78a338a9e712d79da54ad3dabf7981535de31d75))

## [1.11.0](https://github.com/didit-protocol/sdk-java/compare/v1.10.0...v1.11.0) (2026-11-13)


### Features

* **spec:** sync API spec 2026-11-13 ([2be1470](https://github.com/didit-protocol/sdk-java/commit/2be14702d0be46d6fae9ecf7d9d8dc9ec7a882c4))

## [1.10.0](https://github.com/didit-protocol/sdk-java/compare/v1.9.0...v1.10.0) (2026-11-12)


### Features

* **spec:** sync API spec 2026-11-12 ([9e5b8bc](https://github.com/didit-protocol/sdk-java/commit/9e5b8bca7e23c4d30c1129c979b3b620e6341be9))

## [1.9.0](https://github.com/didit-protocol/sdk-java/compare/v1.8.2...v1.9.0) (2026-11-12)


### Features

* **spec:** sync API spec 2026-11-12 ([ef26c0b](https://github.com/didit-protocol/sdk-java/commit/ef26c0bbf55ca609d5b6d1623f2ab19ab1156ed9))

## [1.8.2](https://github.com/didit-protocol/sdk-java/compare/v1.8.1...v1.8.2) (2026-11-12)


### Bug Fixes

* **authentication:** a consent 2xx body with trailing content is a malformed response ([f568392](https://github.com/didit-protocol/sdk-java/commit/f56839256277c1fb79e6f3fff67f9f90c2a3b325))
* **authentication:** a consent body that fails mid-read is a fixed-message connection error ([d597c16](https://github.com/didit-protocol/sdk-java/commit/d597c161d7cb2f8ceedfe9163322f96986e1eb56))
* **authentication:** a failure to encode a consent request has a fixed message ([2c95a49](https://github.com/didit-protocol/sdk-java/commit/2c95a49dde169c32f00c86d3cba8026d967001c0))
* **authentication:** a malformed 2xx consent error keeps no parser exception as its cause ([4c63b35](https://github.com/didit-protocol/sdk-java/commit/4c63b35cf7fe6b384fe4de4f6c746414800e02cd))
* **authentication:** a malformed consent response has a fixed message, never parser text ([da9b0d7](https://github.com/didit-protocol/sdk-java/commit/da9b0d7fbfaffc586487ebc840985b80399de44c))
* **authentication:** collect consent secrets from the JSON the request carries ([d48cf64](https://github.com/didit-protocol/sdk-java/commit/d48cf640ec80f85012741bbc8e7163136ceacce6))
* **authentication:** read consent secrets from the bytes that were sent ([0131ae9](https://github.com/didit-protocol/sdk-java/commit/0131ae94d49dd9a76f48ca13c5503c87e11ada36))
* **authentication:** redact the parsed agent-consent response structurally ([ff629ae](https://github.com/didit-protocol/sdk-java/commit/ff629ae2dda932e872080c41fc9a4c72a2de8c81))
* **authentication:** redact the parsed agent-consent response, not its raw text ([2243c3f](https://github.com/didit-protocol/sdk-java/commit/2243c3f96eaf73d793d3f7ddd5bbad0659051252))
* **authentication:** sanitize the whole consent response once on receipt ([890f943](https://github.com/didit-protocol/sdk-java/commit/890f9439b75ab16bd69d4d3f55f5baadba7ce6c4))
* **authentication:** successful consent responses reach the caller unchanged; fold header-name case; deep bodies are not JSON ([16293e7](https://github.com/didit-protocol/sdk-java/commit/16293e7b4bf6c4d635c9bcbbff551f4dbf0cfcce))
* **authentication:** the approval-options call encodes through the same fixed-message wrapper ([53d4e71](https://github.com/didit-protocol/sdk-java/commit/53d4e715ea6db678abf0141084add73745917210))
* **authentication:** treat only assertion strings of 16+ characters as secrets ([f2e78fd](https://github.com/didit-protocol/sdk-java/commit/f2e78fdd4e20095ce2d66d34a041a3389f7c90ea))
* **authentication:** withhold transport text, redact empty bodies, reject trailing content, keep safe key names ([0070ccb](https://github.com/didit-protocol/sdk-java/commit/0070ccb08e971633ef445f7d86aa5f41ed7b71e3))

## [1.8.1](https://github.com/didit-protocol/sdk-java/compare/v1.8.0...v1.8.1) (2026-11-11)


### Bug Fixes

* **authentication:** redact every string of the consent assertion from errors ([771cbb7](https://github.com/didit-protocol/sdk-java/commit/771cbb7bb54603ff76084c8d3637091f4181907a))

## [1.8.0](https://github.com/didit-protocol/sdk-java/compare/v1.7.0...v1.8.0) (2026-11-11)


### Features

* **spec:** sync API spec 2026-11-11 ([2136356](https://github.com/didit-protocol/sdk-java/commit/21363562e575314d6f19d1b622e75bb1a872e03e))


### API changes that can break typed code

* **spec:** `POST /v3/organization/{organization_id}/application/{application_id}/cases/` request body `links[].entity_type`: added (required) ([2136356](https://github.com/didit-protocol/sdk-java/commit/21363562e575314d6f19d1b622e75bb1a872e03e))
* **spec:** `POST /v3/organization/{organization_id}/application/{application_id}/cases/` request body `links[].entity_uuid`: added (required) ([2136356](https://github.com/didit-protocol/sdk-java/commit/21363562e575314d6f19d1b622e75bb1a872e03e))
* **spec:** `POST /v3/organization/{organization_id}/application/{application_id}/cases/blueprints/{blueprint_uuid}/publish/` response `content_config`: type changed from any to object ([2136356](https://github.com/didit-protocol/sdk-java/commit/21363562e575314d6f19d1b622e75bb1a872e03e))

## [1.7.0](https://github.com/didit-protocol/sdk-java/compare/v1.6.0...v1.7.0) (2026-11-11)


### Features

* **spec:** sync API spec 2026-11-11 ([804ff61](https://github.com/didit-protocol/sdk-java/commit/804ff61ceb043c8a5846eca6e0baa869f311201e))

## [1.6.0](https://github.com/didit-protocol/sdk-java/compare/v1.5.0...v1.6.0) (2026-11-11)


### Features

* **spec:** sync API spec 2026-11-11 ([cb47614](https://github.com/didit-protocol/sdk-java/commit/cb47614e7be7e1b9589d124eb9fd6ac20a7e32e3))

## [1.5.0](https://github.com/didit-protocol/sdk-java/compare/v1.4.0...v1.5.0) (2026-11-11)


### Features

* **spec:** sync API spec 2026-11-11 ([9f29c24](https://github.com/didit-protocol/sdk-java/commit/9f29c24f63876aa573c402c6a494cf37c230051b))
* **spec:** sync API spec 2026-11-11 ([15e55b4](https://github.com/didit-protocol/sdk-java/commit/15e55b49810a690840c519fb16dd427bb517969d))
* **spec:** sync API spec 2026-11-11 ([19220ae](https://github.com/didit-protocol/sdk-java/commit/19220aefab9d329ae33fe7b42208afe661a256f8))
* **spec:** sync API spec 2026-11-11 ([d290604](https://github.com/didit-protocol/sdk-java/commit/d29060448767a4195fc60a6bcbc60a49af2f75ea))
* **spec:** sync API spec 2026-11-11 ([6e4c595](https://github.com/didit-protocol/sdk-java/commit/6e4c5953127e5f67d1a8b33dd13ccab53035b350))
* **spec:** sync API spec 2026-11-11 ([52da1cf](https://github.com/didit-protocol/sdk-java/commit/52da1cfe4a68acc3d09da2ab636c617f68485666))
* **spec:** sync API spec 2026-11-11 ([b98f421](https://github.com/didit-protocol/sdk-java/commit/b98f421722860cc1fdc559e11fc8f7b65cdb7b4f))

## [1.4.0](https://github.com/didit-protocol/sdk-java/compare/v1.3.0...v1.4.0) (2026-11-09)


### Features

* **spec:** sync API spec 2026-11-09 ([a02ccc0](https://github.com/didit-protocol/sdk-java/commit/a02ccc0e6264fc64d8c90e24cc4e130fca62b5b3))

## [1.3.0](https://github.com/didit-protocol/sdk-java/compare/v1.2.0...v1.3.0) (2026-11-07)


### Features

* **spec:** sync API spec 2026-11-07 ([f58ae72](https://github.com/didit-protocol/sdk-java/commit/f58ae72b155119a00c306649133362a738c1f28f))

## [1.2.0](https://github.com/didit-protocol/sdk-java/compare/v1.1.0...v1.2.0) (2026-11-07)


### Features

* **spec:** sync API spec 2026-11-07 ([d25900d](https://github.com/didit-protocol/sdk-java/commit/d25900d399522ff743e97e41bf057bd2d0094842))

## [1.1.0](https://github.com/didit-protocol/sdk-java/compare/v1.0.1...v1.1.0) (2026-11-05)


### Features

* **spec:** sync API spec 2026-11-05 (application data location) ([3fc10b2](https://github.com/didit-protocol/sdk-java/commit/3fc10b2491f36db570bd42a38efc0f81ebfd0931))

## [1.0.1](https://github.com/didit-protocol/sdk-java/compare/v1.0.0...v1.0.1) (2026-10-29)


### Bug Fixes

* **release:** tag releases as v1.0.0 ([#16](https://github.com/didit-protocol/sdk-java/issues/16)) ([d9b1514](https://github.com/didit-protocol/sdk-java/commit/d9b151405068070465873649f134a55d0f1466f9))


### Miscellaneous Chores

* release 1.0.1 ([cfe08da](https://github.com/didit-protocol/sdk-java/commit/cfe08da8d1d7a847ff08548aaa548484c1f2b4d3))

## [1.0.0](https://github.com/didit-protocol/sdk-java/compare/didit-java-v0.1.0...didit-java-v1.0.0) (2026-10-29)


### ⚠ BREAKING CHANGES

* **spec:** the API spec sync changes the SDK surface (nullable fields, removed fields, account.organizations.list returns a page, the session decision response is the SessionDecision component).

### Features

* add bank.account_check (POST /v3/bank/account-check/) and bank_verifications on the decision ([7b3705d](https://github.com/didit-protocol/sdk-java/commit/7b3705dd23e903778a78049633c1129d2ad7d784))
* **spec:** sync API spec 2026-10-23 ([#6](https://github.com/didit-protocol/sdk-java/issues/6)) ([7e6b5dd](https://github.com/didit-protocol/sdk-java/commit/7e6b5dd85bc424f6fc2c394778131dcb48fda276))
* **spec:** sync API spec 2026-10-27 ([#13](https://github.com/didit-protocol/sdk-java/issues/13)) ([f9c1bb4](https://github.com/didit-protocol/sdk-java/commit/f9c1bb42234e074234346e19a1df288c18c2b234))


### Miscellaneous Chores

* release 1.0.0 ([058812d](https://github.com/didit-protocol/sdk-java/commit/058812d43421cfec22a8b89e8bd9888b600d6fe6))
