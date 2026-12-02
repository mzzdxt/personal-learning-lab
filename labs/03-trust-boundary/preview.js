const bridge = document.querySelector('#bridge');
const permission = document.querySelector('#permission');

bridge.textContent = typeof window.workbench === 'undefined' ? '桌面接口未开放。' : '桌面接口已开放。';

document.querySelector('#request-location').addEventListener('click', () => {
  navigator.geolocation.getCurrentPosition(
    () => { permission.textContent = '定位权限已授予。'; },
    (error) => {
      permission.textContent = error.code === error.PERMISSION_DENIED
        ? '定位权限被拒绝。'
        : '定位请求失败。';
    },
    { timeout: 3000 },
  );
});
