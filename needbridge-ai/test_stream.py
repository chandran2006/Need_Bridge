from dotenv import load_dotenv
load_dotenv()
import os, httpx, json, logging
logging.basicConfig(level=logging.DEBUG)

key = os.getenv('GEMINI_API_KEY', '')
model = 'gemini-3.8-flash'

client = httpx.Client(
    base_url='https://generativelanguage.googleapis.com/v1beta',
    timeout=httpx.Timeout(30, connect=10.0),
    follow_redirects=True,
)

url = f'/models/{model}:generateContent'
body = {
    'contents': [{'role': 'user', 'parts': [{'text': 'Reply with exactly one word: ok'}]}],
    'generationConfig': {'temperature': 0.0, 'maxOutputTokens': 64, 'responseMimeType': 'text/plain'}
}

# Test with stream (as the existing code does)
print('--- stream test ---')
try:
    with client.stream('POST', url, json=body, params={'key': key}, timeout=httpx.Timeout(30)) as response:
        print('status:', response.status_code)
        # The existing code does NOT pass key as param - it's in the URL via base_url
        # Actually the existing code doesn't add the key at all! Let's check...
        data = response.json()
        print('json keys:', list(data.keys()) if isinstance(data, dict) else type(data))
except Exception as e:
    print('Exception:', type(e).__name__, str(e)[:200])

client.close()
