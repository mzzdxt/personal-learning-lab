const button = document.querySelector('#increment');
const count = document.querySelector('#count');
let clicks = 0;

button.addEventListener('click', () => {
  clicks += 1;
  count.value = clicks;
});
