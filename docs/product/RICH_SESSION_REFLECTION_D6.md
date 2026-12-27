# Rich Session Reflection, D6

The essential manual flow remains date, duration, and technique. Reflection is optional and starts collapsed. It stores `gratitudeText` on `MeditationSession` and structured `SessionObservation` rows for selected catalog options.

The supported product taxonomy is BODY_SENSATION, PHYSICAL_STATE, BREATH_OBSERVATION, MENTAL_TOPIC, ATTENTION_STATE, EMOTION, and DIFFICULTY. The existing model contract has fewer serialized categories, so PHYSICAL_STATE, BREATH_OBSERVATION, MENTAL_TOPIC, and ATTENTION_STATE use canonical keys under the supported CONTEXT storage category. This is documented divergence, not a model change.

Time modes are DATE_TIME for “Acabo de terminar” and “Elegir fecha y hora”, and DATE_ONLY for “No recuerdo la hora”. DATE_TIME uses America/La_Paz, validates future start/end, and derives localDate from the start instant. DATE_ONLY never fabricates midnight.

Original user-entered data: gratitude text, selected options, optional raw text, date/time, duration, technique, and note. Derived data: displayed local time, previews, category grouping, and option search/filter state.
