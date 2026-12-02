// 안내 페이지(마이페이지 · 서비스 안내 · 개인정보 처리방침) 맨 위 ← 단추
// 우리 사이트에서 왔으면 뒤로 (지도 화면 상태 그대로), 아니면(주소로 바로 들어옴) href 대로 지도 화면으로
(function () {
  var btn = document.getElementById("pageBackBtn");
  if (!btn) return;
  btn.addEventListener("click", function (e) {
    var fromHere = false;
    try {
      fromHere = !!document.referrer && new URL(document.referrer).origin === location.origin;
    } catch (err) {
      fromHere = false;
    }
    if (fromHere && history.length > 1) {
      e.preventDefault();
      history.back();
    }
  });
})();
