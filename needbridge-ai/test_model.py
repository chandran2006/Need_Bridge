from dotenv import load_dotenv
load_dotenv()
import os, httpx, json

key = os.getenv('GEMINI_API_KEY', '')
model = 'gemini-3.8-flash'

url = f'https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent?key={key}'
body = {
    'contents': [{'role': 'user', 'parts': [{'text': 'Reply with exactly one word: ok'}]}],
    'generationConfig': {'temperature': 0.0, 'maxOutputTokens': 256, 'responseMimeType': 'text/plain'}
}
r = httpx.post(url, json=body, timeout=30)
print('Status:', r.status_code)
data = r.json()
try:
    text = data['candidates'][0]['content']['parts'][0]['text']
    print('Response:', repr(text))
    print('Model version:', data.get('modelVersion'))
except Exception:
    print('Raw:', json.dumps(data, indent=2)[:500])
