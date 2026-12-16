import { HeartHandshake } from 'lucide-react'
import { Link } from 'react-router-dom'

export function Brand() {
  return <Link to="/" className="brand"><span className="brand-icon"><HeartHandshake size={21} aria-hidden /></span>Together<span className="brand-dot">.</span></Link>
}
