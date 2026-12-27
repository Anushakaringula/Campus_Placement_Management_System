import { Toaster } from 'react-hot-toast'
import ServerStartNotice from './components/ServerStartNotice'
import AuthProvider from './context/AuthProvider'
import AppRoutes from './routes/AppRoutes'

export default function App() {
  return (
    <AuthProvider>
      <AppRoutes />
      <ServerStartNotice />
      <Toaster
        position="bottom-right"
        toastOptions={{ duration: 4000, style: { fontSize: '0.875rem', color: '#0f172a' } }}
      />
    </AuthProvider>
  )
}
