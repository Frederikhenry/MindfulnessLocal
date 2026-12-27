# Observation Catalog, D6

System keys are `system.observation.<conceptual-category>.<stable-suffix>`. User keys are `user.observation.<conceptual-category>.<uuid>`. Seeding reads all supported storage categories, inserts only missing canonical keys, preserves renamed or inactive rows, and skips normalized name collisions without reactivation.

The persisted categories remain TECHNIQUE, EMOTION, BODY_SENSATION, DISTRACTION, and CONTEXT. D6 maps the conceptual categories as follows: BODY_SENSATION to BODY_SENSATION, EMOTION to EMOTION, DIFFICULTY to DISTRACTION, and PHYSICAL_STATE/BREATH_OBSERVATION/MENTAL_TOPIC/ATTENTION_STATE to CONTEXT. This keeps Room schema v1 and the 1.0.0 model contract unchanged.

Custom names are trimmed, internal whitespace is collapsed, limited to 80 characters, rejected when duplicated case-insensitively against active or inactive rows, and never persisted as the literal `Otro`.

`Ninguna` is exclusive within DIFFICULTY and is validated in the domain use case as well as the UI.
