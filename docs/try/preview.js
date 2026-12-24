// This is a guided illustration. No device, user data, permissions or network calls.
'use strict';
const get = id => document.getElementById(id);
let stage = 0;
let english = location.hash === '#en';
const labels = {
  lang: ['English', '한국어'],
  label: ['설치 없이 미리보기', 'Interactive preview'],
  headline: ['한 주문을 두 사람이 이어서 처리해 보세요.', 'Pass one order between two teammates.'],
  info: ['휴대폰에서 두 사람을 승인한 뒤부터 시작합니다. 실제 기기와 연결되지 않는 가상 연습입니다.', 'Try both roles after the phone owner has approved them. This simulation connects to no devices.'],
  phone: ['공유 업무폰','Team phone'], mock:['가상 주문','Practice'], item:['샘플 상품 012','Sample item 012'],
  reset:['처음부터','Restart'], a:['PC 1 · 검수','PC 1 · Inspect'],b:['PC 2 · 포장','PC 2 · Pack'],
  next:['테스트폰에서 직접 해 볼까요?','Try it on an authorized test phone'],
  requirements:['Android 14 이상 ARM64 · Windows 64비트 · 같은 사설 와이파이','Android 14+ ARM64 · Windows x64 · Same private Wi-Fi'],
  safety:['알파 버전입니다. 권한을 추가하지 않고 앱 안의 연습 주문만 사용하세요.','Korean alpha. Use only the built-in practice order. Leave screen capture and accessibility off.'],
  download:['무료 시험판 받기','Get the free alpha'],feedback:['실제 설치 후 의견 남기기','Report a device test']
};
const steps = [
  [1,'PC 1에서 조작을 시작하세요.','Take control on PC 1.','조작 시작','Take control'],
  [1,'검수를 마치세요. 그동안 PC 2는 같은 주문을 볼 수 있습니다.','Finish inspecting. PC 2 can see the same order.','검수 완료','Finish check'],
  [1,'다음 사람이 작업할 수 있게 조작권을 반납하세요.','Release control so your teammate can continue.','조작권 반납','Release'],
  [2,'PC 2에서 조작을 시작해 보세요. 검수 기록은 그대로입니다.','Take control on PC 2. The inspection is saved.','조작 시작','Take control'],
  [2,'PC 2에서 포장을 마치면 두 사람 모두 결과를 봅니다.','Finish packing. Both PCs see the result.','포장 완료','Finish packing'],
  [2,'포장을 마쳤습니다. PC 2에서도 조작권을 반납하세요.','Packing is complete. Release control on PC 2.','조작권 반납','Release'],
  [0,'인계 성공! 검수부터 포장까지 가상 주문 한 건을 마쳤습니다.','Done! You handed off one practice order from inspection to packing.']
];
function draw(moveFocus=false) {
  const n = Number(english);
  const value = (ko,en) => english ? en : ko;
  document.documentElement.lang = value('ko','en');
  for(const [id,pair] of Object.entries(labels)) get(id).textContent = pair[n];
  const [pc,ko,en,action,actionEn] = steps[stage];
  const driver = stage===1 || stage===2 ? 1 : stage===4 || stage===5 ? 2 : 0;
  get('step').textContent = pc ? (stage+1)+' / 6' : value('연습 완료','Practice complete');
  get('prompt').textContent = value(ko,en);
  for(const [id,done,start,end] of [
    ['check',stage>=2,value('상품 검수 대기','Check pending'),value('상품 검수 완료','Checked')],
    ['pack',stage>=5,value('포장 확인 대기','Packing pending'),value('포장 확인 완료','Packed')]]) {
    get(id).textContent=done ? '✓  '+end : '○  '+start;
    get(id).classList.toggle('done',done);
  }
  for(const num of [1,2]) {
    const active = pc===num;
    const button = get('act'+num);
    button.disabled = !active;
    get(num===1?'one':'two').classList.toggle('current',active);
    get('s'+num).textContent = driver===num ? value('조작 중','In control') : value('함께 보는 중','Viewing');
    button.textContent = active ? value(action,actionEn) : !pc ? value('완료','Done') : driver ? value('반납 대기 중','Waiting') : value('순서 대기','Up next');
  }
  get('demo').hidden=false;
  if(moveFocus) get(pc?'act'+pc:'reset').focus({preventScroll:true});
}
for(const num of [1,2]) get('act'+num).addEventListener('click',()=>{
  if(steps[stage][0]===num){stage++;draw(true);}
});
get('reset').addEventListener('click',()=>{stage=0;draw(true);});
get('lang').addEventListener('click',()=>{english=!english;draw();});
draw();
