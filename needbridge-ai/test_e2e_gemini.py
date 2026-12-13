"""
End-to-end test: GeminiService health probe + comprehend with gemini-3.8-flash.
Run from needbridge-ai directory with the venv active.
"""
from dotenv import load_dotenv
load_dotenv()

import sys, os
sys.path.insert(0, os.path.dirname(__file__))

from app.services.gemini_service import gemini_service

# --- health probe ---
print("=== Health probe ===")
ok, err = gemini_service.health()
print("OK:", ok, "| Error:", err)
assert ok, f"Health probe failed: {err}"

# --- comprehend ---
print("\n=== Comprehend ===")
text = "Flood in Chennai. 50 families need 100 food packets and 200 water bottles urgently."
result = gemini_service.comprehend(text)
print("model_used:", result.model_used)
print("fallback_used:", result.fallback_used)
print("error:", result.error)
print("structured_valid:", result.structured_valid)
print("structured:", result.structured)
print("explanatory_text:", result.explanatory_text)
assert not result.fallback_used, f"Fallback was used: {result.error}"
assert result.structured_valid, f"Structured output invalid: {result.error}"
print("\nAll assertions passed.")
