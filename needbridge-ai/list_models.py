from dotenv import load_dotenv
load_dotenv()
import os, httpx, json, sys

key = os.getenv('GEMINI_API_KEY', '')
r = httpx.get(
    'https://generativelanguage.googleapis.com/v1beta/models?key=' + key + '&pageSize=200',
    timeout=20
)
data = r.json()
models = data.get('models', [])
print('Total:', len(models))
for m in models:
    name = m.get('name', '')
    disp = m.get('displayName', '')
    methods = m.get('supportedGenerationMethods', [])
    if 'generateContent' in methods:
        print(name, '|', disp)
