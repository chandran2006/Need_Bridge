from dotenv import load_dotenv
load_dotenv()
import os
from app.services.grounded_comprehension import _env_config, GeminiClient

cfg = _env_config()
print('model:', cfg.model)
print('max_output_tokens:', cfg.max_output_tokens)
client = GeminiClient(cfg)
ok, err = client.health_probe()
print('health ok:', ok)
print('health err:', err)
