/** SAFE SENSE design tokens. Navy + teal brand; green / amber / red are reserved for safety states. */
/** @type {import('tailwindcss').Config} */
export default {
  content: ['./index.html', './src/**/*.{js,jsx}'],
  theme: {
    extend: {
      colors: {
        navy: {
          50: '#f1f5fb',
          100: '#e2e9f5',
          200: '#c3d1e8',
          300: '#94acd4',
          400: '#5f80b8',
          500: '#3d5f9c',
          600: '#2c4a82',
          700: '#233b69',
          800: '#1b2d52',
          900: '#13203d',
          950: '#0b1428',
        },
        teal: {
          50: '#effcfa',
          100: '#c9f5ef',
          200: '#95eadf',
          300: '#5ad8cb',
          400: '#2bbfb2',
          500: '#13a398',
          600: '#0c837b',
          700: '#0e6863',
          800: '#105350',
          900: '#114543',
        },
        // safety states only
        safe: { 50: '#ecfdf3', 100: '#d1fadf', 500: '#16a34a', 600: '#15803d', 700: '#166534' },
        caution: { 50: '#fffbeb', 100: '#fef3c7', 500: '#d97706', 600: '#b45309', 700: '#92400e' },
        danger: { 50: '#fef2f2', 100: '#fee2e2', 500: '#dc2626', 600: '#b91c1c', 700: '#991b1b' },
        surface: '#f6f8fb',
      },
      fontFamily: {
        sans: ['Inter', 'ui-sans-serif', 'system-ui', '-apple-system', 'Segoe UI', 'Roboto', 'sans-serif'],
      },
      borderRadius: {
        xl: '0.875rem',
        '2xl': '1.125rem',
        '3xl': '1.5rem',
      },
      boxShadow: {
        card: '0 1px 2px rgba(16, 24, 40, 0.04), 0 1px 3px rgba(16, 24, 40, 0.06)',
        lift: '0 8px 24px -8px rgba(19, 32, 61, 0.18)',
        sos: '0 10px 30px -6px rgba(220, 38, 38, 0.55)',
      },
      keyframes: {
        'pulse-ring': {
          '0%': { transform: 'scale(0.9)', opacity: '0.7' },
          '100%': { transform: 'scale(1.6)', opacity: '0' },
        },
        'slide-up': {
          '0%': { transform: 'translateY(12px)', opacity: '0' },
          '100%': { transform: 'translateY(0)', opacity: '1' },
        },
      },
      animation: {
        'pulse-ring': 'pulse-ring 1.6s cubic-bezier(0.2, 0.6, 0.4, 1) infinite',
        'slide-up': 'slide-up 0.25s ease-out',
      },
    },
  },
  plugins: [],
};
