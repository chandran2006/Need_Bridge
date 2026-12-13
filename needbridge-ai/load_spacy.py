import os
os.environ["AI_SPACY_ENABLED"] = "true"
os.environ["AI_SPACY_MODEL"] = "en_core_web_sm"
from app.services.nlp import spacy_pipeline
print("available:", spacy_pipeline.available)
print("loaded:", spacy_pipeline.loaded)
print("mode:", spacy_pipeline.mode)
print("error:", spacy_pipeline.error)
print("model_name:", spacy_pipeline.model_name)
print("ner_available:", spacy_pipeline.ner_available)
print("pipeline:", spacy_pipeline._nlp.pipe_names if spacy_pipeline.loaded else None)
