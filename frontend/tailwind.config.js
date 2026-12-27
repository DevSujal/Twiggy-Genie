/** @type {import('tailwindcss').Config} */
export default {
  content: ['./index.html', './src/**/*.{js,ts,jsx,tsx}'],
  theme: {
    extend: {
      colors: {
        twiggy: {
          50: '#FFF4EB',
          100: '#FFE4CE',
          200: '#FFC599',
          500: '#FC8019',
          600: '#E56700',
          700: '#C25100',
        },
        cream: '#FAF8F5',
      },
      fontFamily: {
        sans: ['Inter', 'system-ui', '-apple-system', 'Segoe UI', 'Roboto', 'sans-serif'],
      },
    },
  },
  plugins: [],
};
