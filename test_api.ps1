$body = '{"context":{"client":{"clientName":"WEB_REMIX","clientVersion":"1.20240702.01.00","platform":"DESKTOP"}},"browseId":"FEmusic_home"}'
$resp = Invoke-RestMethod -Uri "https://music.youtube.com/youtubei/v1/browse?key=AIzaSyC9XL3ZjWddXya6X74dJoCTL-KKVH2y5Ok" -Method Post -ContentType "application/json" -Body $body
$resp | ConvertTo-Json -Depth 15 | Out-File home_response.json
