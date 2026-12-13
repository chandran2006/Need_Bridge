from fastapi import APIRouter

from app.schemas.extraction import DuplicateCheckRequest, DuplicateCheckResponse
from app.services.duplicate_matcher import check_duplicates

router = APIRouter(prefix="/ai", tags=["ai"])


@router.post("/check-duplicates", response_model=DuplicateCheckResponse)
def check_duplicate_requests(request: DuplicateCheckRequest) -> DuplicateCheckResponse:
    return check_duplicates(request)
