import { type RouteConfig, index, route } from '@react-router/dev/routes';

// The public statistics page and a page with the logged in user
export default [
    index('routes/stats.tsx'),
    route('user', 'routes/user.tsx'),
] satisfies RouteConfig;
