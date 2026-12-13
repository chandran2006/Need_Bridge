from fastapi import FastAPI

from app.routes.duplicates import router as duplicates_router
from app.routes.extraction import router as extraction_router
from app.routes.system import router as system_router
from app.schemas.extraction import ExtractionResponse as MessageExtractionResponse
from app.schemas.extraction import MessageExtractionRequest

app = FastAPI(title="NeedBridge AI Service", version="0.2.0")
app.include_router(system_router)
app.include_router(extraction_router)
app.include_router(duplicates_router)

# Keep the old model names importable from app.main.
__all__ = ["app", "MessageExtractionRequest", "MessageExtractionResponse"]
