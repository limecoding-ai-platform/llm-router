import { createContext, useContext } from 'react'

export type Theme = 'dark' | 'light' | 'system'
type ThemeState = { theme: Theme; setTheme: (theme: Theme) => void }
export const ThemeProviderContext = createContext<ThemeState>({
  theme: 'system',
  setTheme: () => null,
})
export function useTheme() {
  return useContext(ThemeProviderContext)
}
