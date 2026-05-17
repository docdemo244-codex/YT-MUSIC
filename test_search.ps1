$body = '{"context":{"client":{"clientName":"WEB_REMIX","clientVersion":"1.20240702.01.00","platform":"DESKTOP"}},"query":"bad bunny","params":"EgWKAQIIAWoKEAkQBRAKEAMQBA%3D%3D"}'
$resp = Invoke-RestMethod -Uri "https://music.youtube.com/youtubei/v1/search?key=AIzaSyC9XL3ZjWddXya6X74dJoCTL-KKVH2y5Ok" -Method Post -ContentType "application/json" -Body $body
$resp | ConvertTo-Json -Depth 15 | Out-File search_response.json
