export default {
  fetch(request) {
    const url = new URL(request.url);
    url.protocol = 'https:';
    url.hostname = 'rozbudget.download';
    return Response.redirect(url.toString(), 301);
  },
};
