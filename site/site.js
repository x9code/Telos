const root = document.documentElement;
const theme = document.querySelector('.theme');
const hero = document.querySelector('.phone img');
const dayScreen = hero.getAttribute('src');
const toggle = document.querySelector('.toggle');
const nav = document.querySelector('nav');

function setTheme(dark) {
  root.classList.toggle('dark', dark);
  theme.setAttribute('aria-label', dark ? 'Use light theme' : 'Use dark theme');
  hero.src = dark ? dayScreen.replace('today.png', 'dark.png') : dayScreen;
  document.querySelector('meta[name="theme-color"]').content = dark ? '#23241f' : '#fbf8f1';
}
theme.hidden = false;
theme.onclick = () => setTheme(!root.classList.contains('dark'));

function menu(open) {
  nav.classList.toggle('open', open);
  toggle.setAttribute('aria-expanded', String(open));
}
toggle.onclick = () => menu(!nav.classList.contains('open'));
document.addEventListener('click', event => {
  if (!toggle.contains(event.target)) menu(false);
});
document.addEventListener('keydown', event => {
  if (event.key === 'Escape' && nav.classList.contains('open')) {
    menu(false);
    toggle.focus();
  }
});

const strip = document.querySelector('.strip');
const shots = [...strip.querySelectorAll('.shot')];
const [back, next] = document.querySelectorAll('.arrows button');
function scrollBySlide(direction) {
  const step = shots[1].offsetLeft - shots[0].offsetLeft;
  strip.scrollBy({
    left: direction * step,
    behavior: matchMedia('(prefers-reduced-motion: reduce)').matches ? 'instant' : 'smooth'
  });
}
function updateButtons() {
  back.disabled = strip.scrollLeft <= 1;
  next.disabled = strip.scrollLeft + strip.clientWidth >= strip.scrollWidth - 1;
}
back.onclick = () => scrollBySlide(-1);
next.onclick = () => scrollBySlide(1);
strip.addEventListener('scroll', updateButtons, {passive: true});
window.addEventListener('resize', updateButtons);
updateButtons();

const viewer = document.querySelector('dialog');
const preview = viewer.querySelector('img');
const [closeButton, previousPhoto, nextPhoto] = viewer.querySelectorAll('button');
let current = 0;
function showPhoto(index) {
  current = (index + shots.length) % shots.length;
  const shot = shots[current];
  preview.src = shot.href;
  preview.alt = shot.querySelector('img').alt;
  viewer.querySelector('span').textContent = shot.textContent.trim();
}
// The tour and gallery share one keyboard-accessible viewer.
const steps = [...document.querySelectorAll('.tour-steps details')];
for (const step of steps) {
  step.querySelector('summary').onclick = event => {
    event.preventDefault();
    const stacked = getComputedStyle(step.querySelector('.tour-phone')).position === 'static';
    if (stacked && step.open) {
      step.open = false;
      return;
    }
    for (const item of steps) item.open = item === step;
    if (stacked) step.scrollIntoView({block: 'start'});
  };
}
document.querySelectorAll('.tour-phone, .widget-photo, .shot').forEach(link => {
  link.onclick = event => {
    const index = shots.findIndex(shot => shot.href === link.href);
    if (index < 0 || !viewer.showModal || event.ctrlKey || event.metaKey || event.shiftKey) return;
    event.preventDefault();
    showPhoto(index);
    viewer.showModal();
  };
});
closeButton.onclick = () => viewer.close();
previousPhoto.onclick = () => showPhoto(current - 1);
nextPhoto.onclick = () => showPhoto(current + 1);
viewer.onkeydown = event => {
  if (event.key === 'ArrowLeft') showPhoto(current - 1);
  if (event.key === 'ArrowRight') showPhoto(current + 1);
};
